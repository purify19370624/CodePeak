package com.codeleap.judge;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import com.codeleap.common.BizException;
import com.codeleap.common.PageResult;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.entity.ProblemTestCase;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.mapper.ProblemTestCaseMapper;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;

import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JudgeService {

    private final JudgeSubmissionMapper submissionMapper;
    private final JudgeCaseResultMapper caseResultMapper;
    private final ProblemMapper problemMapper;
    private final ProblemTestCaseMapper testCaseMapper;
    private final JudgeTaskService judgeTaskService;
    private final JudgeRateLimiter rateLimiter;
    private final int maxActivePerUser;
    private final int maxQueueSize;

    public JudgeService(JudgeSubmissionMapper submissionMapper, JudgeCaseResultMapper caseResultMapper,
                        ProblemMapper problemMapper,
                        ProblemTestCaseMapper testCaseMapper, JudgeTaskService judgeTaskService,
                        JudgeRateLimiter rateLimiter,
                        @Value("${judge.max-active-per-user:3}") int maxActivePerUser,
                        @Value("${judge.max-queue-size:200}") int maxQueueSize) {
        this.submissionMapper = submissionMapper;
        this.caseResultMapper = caseResultMapper;
        this.problemMapper = problemMapper;
        this.testCaseMapper = testCaseMapper;
        this.judgeTaskService = judgeTaskService;
        this.rateLimiter = rateLimiter;
        this.maxActivePerUser = Math.max(1, maxActivePerUser);
        this.maxQueueSize = Math.max(1, maxQueueSize);
    }

    // 只有一次 insert，不需要事务；插入提交后再唤醒 worker
    public Long submit(Long userId, JudgeSubmitRequest req) {
        JudgeLanguage language = JudgeLanguage.fromKey(req.language());
        Problem problem = problemMapper.selectOneById(req.problemId());
        if (problem == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "题目不存在");
        }
        if (!"PROGRAMMING".equals(problem.getProblemType())) {
            throw new BizException("非编程题不能提交代码");
        }
        long cases = testCaseMapper.selectCountByQuery(QueryWrapper.create()
            .eq(ProblemTestCase::getProblemId, problem.getId()));
        if (cases == 0) {
            throw new BizException("该题目还没有测试用例");
        }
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
        rateLimiter.checkAndConsume(userId);
        JudgeSubmission submission = new JudgeSubmission();
        submission.setUserId(userId);
        submission.setProblemId(problem.getId());
        submission.setLanguage(language.key());
        submission.setCode(req.code());
        submission.setStatus(JudgeStatus.PENDING.name());
        submission.setTimeUsedMs(0);
        submission.setMemoryUsedKb(0);
        submission.setCreateTime(LocalDateTime.now());
        submission.setAttemptCount(0);
        submissionMapper.insertSelective(submission);
        judgeTaskService.wakeUp();
        return submission.getId();
    }

    public JudgeVO get(Long userId, Long id) {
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
        return JudgeVO.of(submission, caseResults);
    }

    public PageResult<JudgeSubmissionSummaryVO> history(Long userId, int pageNum, int pageSize, Long problemId) {
        int size = Math.min(Math.max(pageSize, 1), 50);
        int current = Math.max(pageNum, 1);
        Page<JudgeSubmission> source = submissionMapper.paginate(current, size,
            QueryWrapper.create()
                .eq(JudgeSubmission::getUserId, userId)
                .eq(JudgeSubmission::getProblemId, problemId, problemId != null)
                .orderBy(JudgeSubmission::getId, false));

        List<Long> problemIds = source.getRecords().stream()
            .map(JudgeSubmission::getProblemId)
            .distinct()
            .toList();
        Map<Long, String> titles = problemIds.isEmpty() ? Map.of()
            : problemMapper.selectListByIds(problemIds).stream()
                .collect(Collectors.toMap(Problem::getId, Problem::getTitle));
        return PageResult.of(source,
            item -> JudgeSubmissionSummaryVO.of(item, titles.get(item.getProblemId())));
    }
}
