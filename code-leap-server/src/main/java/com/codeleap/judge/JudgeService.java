package com.codeleap.judge;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import com.codeleap.activity.ActivityRecordingService;
import com.codeleap.common.BizException;
import com.codeleap.common.PageResult;
import com.codeleap.learning.LearningService;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.version.ProblemVersion;
import com.codeleap.problem.version.ProblemVersionMapper;
import com.codeleap.problem.version.ProblemVersionService;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;

import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class JudgeService {

    private final JudgeSubmissionMapper submissionMapper;
    private final JudgeCaseResultMapper caseResultMapper;
    private final ProblemMapper problemMapper;
    private final ProblemVersionMapper versionMapper;
    private final ProblemVersionService versionService;
    private final LearningService learningService;
    private final JudgeResultCacheService resultCache;
    private final JudgeWakeupService wakeupService;
    private final JudgeAdmissionService admissionService;
    private final JudgeRateLimiter rateLimiter;
    private final ActivityRecordingService activityRecording;
    private final int maxActivePerUser;
    private final int maxQueueSize;

    public JudgeService(JudgeSubmissionMapper submissionMapper, JudgeCaseResultMapper caseResultMapper,
                        ProblemMapper problemMapper,
                        ProblemVersionMapper versionMapper, ProblemVersionService versionService,
                        LearningService learningService, JudgeWakeupService wakeupService,
                        JudgeAdmissionService admissionService, JudgeResultCacheService resultCache,
                        JudgeRateLimiter rateLimiter, ActivityRecordingService activityRecording,
                        @Value("${judge.max-active-per-user:3}") int maxActivePerUser,
                        @Value("${judge.max-queue-size:200}") int maxQueueSize) {
        this.submissionMapper = submissionMapper;
        this.caseResultMapper = caseResultMapper;
        this.problemMapper = problemMapper;
        this.versionMapper = versionMapper;
        this.versionService = versionService;
        this.learningService = learningService;
        this.resultCache = resultCache;
        this.wakeupService = wakeupService;
        this.admissionService = admissionService;
        this.rateLimiter = rateLimiter;
        this.activityRecording = activityRecording;
        this.maxActivePerUser = Math.max(1, maxActivePerUser);
        this.maxQueueSize = Math.max(1, maxQueueSize);
    }

    @Transactional
    public Long submit(Long userId, JudgeSubmitRequest req) {
        JudgeLanguage language = JudgeLanguage.fromKey(req.language());
        if (JudgeCodePreparer.hasEntrypoint(language, req.code())) {
            throw new BizException("请只提交题目要求的函数或方法实现，不要在代码中定义 main 函数或自行编写程序入口");
        }
        ProblemVersion version = versionService.currentPublishedSlim(req.problemId());
        if (!"PROGRAMMING".equals(version.getProblemType())) {
            throw new BizException("非编程题不能提交代码");
        }
        long cases = versionService.versionTestCaseCount(version.getId());
        if (cases == 0) {
            throw new BizException("该题目还没有测试用例");
        }
        JudgeAdmissionService.AdmissionTicket ticket = admissionService.acquire(userId);
        if (ticket == null) {
            checkDatabaseAdmission(userId);
            rateLimiter.checkAndConsume(userId);
        }
        JudgeSubmission submission = new JudgeSubmission();
        submission.setUserId(userId);
        submission.setProblemId(version.getProblemId());
        submission.setProblemVersionId(version.getId());
        submission.setLanguage(language.key());
        submission.setCode(req.code());
        submission.setStatus(JudgeStatus.PENDING.name());
        submission.setTimeUsedMs(0);
        submission.setMemoryUsedKb(0);
        submission.setCreateTime(LocalDateTime.now());
        submission.setAttemptCount(0);
        submission.setAdmissionTicket(ticket == null ? null : ticket.id());
        try {
            submissionMapper.insertSelective(submission);
        } catch (RuntimeException e) {
            admissionService.release(ticket);
            throw e;
        }
        admissionService.bind(ticket, submission.getId());
        if (ticket != null && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        admissionService.release(ticket);
                    }
                }
            });
        }
        learningService.recordEvent(userId, version.getProblemId(), version.getId(), submission.getId(),
            LearningService.SUBMITTED, "version=" + version.getId());
        activityRecording.recordSubmission(userId, submission.getId(), Instant.now());
        wakeupService.wakeUp(submission.getId());
        return submission.getId();
    }

    private void checkDatabaseAdmission(Long userId) {
        long active = submissionMapper.selectCountByQuery(QueryWrapper.create()
            .eq(JudgeSubmission::getUserId, userId)
            .in(JudgeSubmission::getStatus, JudgeStatus.PENDING.name(), JudgeStatus.JUDGING.name()));
        if (active >= maxActivePerUser) {
            throw new BizException(HttpStatus.TOO_MANY_REQUESTS,
                "同时排队或判题的提交不能超过 " + maxActivePerUser + " 个");
        }
        long waiting = submissionMapper.selectCountByQuery(QueryWrapper.create()
            .eq(JudgeSubmission::getStatus, JudgeStatus.PENDING.name()));
        if (waiting >= maxQueueSize) {
            throw new BizException(HttpStatus.TOO_MANY_REQUESTS, "判题队列已满，请稍后再试");
        }
    }

    public JudgeVO get(Long userId, Long id) {
        JudgeVO cached = resultCache.get(userId, id);
        if (cached != null) {
            return cached;
        }
        JudgeSubmission submission = submissionMapper.selectOneById(id);
        // 不是自己的提交也按不存在处理，避免泄露提交 ID 是否存在
        if (submission == null || !Objects.equals(submission.getUserId(), userId)) {
            throw new BizException(HttpStatus.NOT_FOUND, "提交不存在");
        }
        List<JudgeCaseResultVO> caseResults = caseResultMapper.selectListByQuery(
                QueryWrapper.create()
                    .eq(JudgeCaseResult::getSubmissionId, id)
                    .orderBy(JudgeCaseResult::getCaseNo, true))
            .stream()
            .map(JudgeCaseResultVO::of)
            .toList();
        JudgeVO result = JudgeVO.of(submission, caseResults);
        if (JudgeResultCacheService.terminal(submission.getStatus())) {
            resultCache.put(userId, result);
        }
        return result;
    }

    public PageResult<JudgeSubmissionSummaryVO> history(Long userId, int pageNum, int pageSize, Long problemId) {
        int size = Math.min(Math.max(pageSize, 1), 50);
        int current = Math.max(pageNum, 1);
        Page<JudgeSubmission> source = submissionMapper.paginate(current, size,
            QueryWrapper.create()
                .eq(JudgeSubmission::getUserId, userId)
                .eq(JudgeSubmission::getProblemId, problemId, problemId != null)
                .orderBy(JudgeSubmission::getId, false));

        List<Long> versionIds = source.getRecords().stream()
            .map(JudgeSubmission::getProblemVersionId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        Map<Long, ProblemVersion> versions = versionIds.isEmpty() ? Map.of()
            : versionMapper.selectListByIds(versionIds).stream()
                .collect(Collectors.toMap(ProblemVersion::getId, item -> item));
        List<Long> legacyProblemIds = source.getRecords().stream()
            .filter(item -> item.getProblemVersionId() == null)
            .map(JudgeSubmission::getProblemId)
            .distinct()
            .toList();
        Map<Long, Problem> legacyProblems = legacyProblemIds.isEmpty() ? Map.of()
            : problemMapper.selectListByIds(legacyProblemIds).stream()
                .collect(Collectors.toMap(Problem::getId, item -> item));
        return PageResult.of(source,
            item -> {
                ProblemVersion version = item.getProblemVersionId() == null ? null
                    : versions.get(item.getProblemVersionId());
                if (version != null) {
                    return JudgeSubmissionSummaryVO.of(item, version.getTitle());
                }
                Problem problem = legacyProblems.get(item.getProblemId());
                return JudgeSubmissionSummaryVO.of(item, problem == null ? null : problem.getTitle());
            });
    }
}
