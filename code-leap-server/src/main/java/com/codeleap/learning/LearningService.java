package com.codeleap.learning;

import java.time.LocalDateTime;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import com.codeleap.answer.dto.AnswerAccessVO;
import com.codeleap.common.BizException;
import com.codeleap.common.PageResult;
import com.codeleap.judge.JudgeCaseResult;
import com.codeleap.judge.JudgeCaseResultMapper;
import com.codeleap.judge.JudgeDiagnosisQueryMapper;
import com.codeleap.judge.JudgeDiagnosisRow;
import com.codeleap.judge.JudgeDiagnosisSchema;
import com.codeleap.judge.JudgeStatus;
import com.codeleap.judge.JudgeSubmission;
import com.codeleap.judge.JudgeSubmissionMapper;
import com.codeleap.problem.version.ProblemVersion;
import com.codeleap.problem.version.ProblemVersionHint;
import com.codeleap.problem.version.ProblemVersionMapper;
import com.codeleap.problem.version.ProblemVersionService;
import com.codeleap.problem.version.ProblemVersionTag;
import com.codeleap.problem.version.ProblemVersionTagMapper;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.mapper.ProblemMapper;
import com.mybatisflex.core.query.QueryWrapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 统一计算尝试、掌握、提示解锁和下一步建议，避免前后端各自维护一套规则。 */
@Service
public class LearningService {

    private static final Logger log = LoggerFactory.getLogger(LearningService.class);

    public static final String SUBMITTED = "SUBMITTED";
    public static final String HINT_VIEWED = "HINT_VIEWED";
    public static final String ANSWER_VIEWED = "ANSWER_VIEWED";

    private static final Set<String> FAILURE_STATUSES = Set.of(
        JudgeStatus.CE.name(), JudgeStatus.WA.name(), JudgeStatus.TLE.name(),
        JudgeStatus.MLE.name(), JudgeStatus.OLE.name(), JudgeStatus.RE.name());

    private final JudgeSubmissionMapper submissionMapper;
    private final JudgeCaseResultMapper caseResultMapper;
    private final ProblemVersionMapper versionMapper;
    private final ProblemMapper problemMapper;
    private final ProblemVersionTagMapper versionTagMapper;
    private final ProblemVersionService versionService;
    private final LearningEventMapper eventMapper;
    private final LearningDiagnosisService diagnosisService;
    private final LearningStatsMapper statsMapper;
    private final LearningDashboardCacheService dashboardCache;
    private final JudgeDiagnosisQueryMapper diagnosisQueryMapper;
    private final JudgeDiagnosisSchema diagnosisSchema;
    private final AtomicBoolean schemaFallbackWarned = new AtomicBoolean(false);

    public LearningService(JudgeSubmissionMapper submissionMapper,
                           JudgeCaseResultMapper caseResultMapper,
                           ProblemVersionMapper versionMapper,
                           ProblemMapper problemMapper,
                           ProblemVersionTagMapper versionTagMapper,
                           ProblemVersionService versionService,
                           LearningEventMapper eventMapper,
                           LearningDiagnosisService diagnosisService,
                           LearningStatsMapper statsMapper,
                           LearningDashboardCacheService dashboardCache,
                           JudgeDiagnosisQueryMapper diagnosisQueryMapper,
                           JudgeDiagnosisSchema diagnosisSchema) {
        this.submissionMapper = submissionMapper;
        this.caseResultMapper = caseResultMapper;
        this.versionMapper = versionMapper;
        this.problemMapper = problemMapper;
        this.versionTagMapper = versionTagMapper;
        this.versionService = versionService;
        this.eventMapper = eventMapper;
        this.diagnosisService = diagnosisService;
        this.statsMapper = statsMapper;
        this.dashboardCache = dashboardCache;
        this.diagnosisQueryMapper = diagnosisQueryMapper;
        this.diagnosisSchema = diagnosisSchema;
    }

    public AnswerAccessVO access(Long userId, Long problemId) {
        ProblemVersion version = versionService.currentPublishedSlim(problemId);
        List<JudgeSubmission> submissions = userVersionSubmissions(userId, problemId, version.getId());
        AttemptSummary summary = summarize(submissions, version, userId);
        return new AnswerAccessVO(
            summary.referenceUnlocked,
            submissions.size(),
            summary.completedAttempts,
            summary.failedAttempts,
            summary.availableHintCount,
            summary.nextAction
        );
    }

    public LearningModels.ProblemLearningVO overview(Long userId, Long problemId) {
        ProblemVersion version = versionService.currentPublishedSlim(problemId);
        List<JudgeSubmission> submissions = userVersionSubmissions(userId, problemId, version.getId());
        AttemptSummary summary = summarize(submissions, version, userId);
        List<JudgeSubmission> educational = educational(submissions);
        JudgeSubmission latestEducational = educational.isEmpty() ? null : educational.get(0);
        LearningModels.DiagnosisVO diagnosis = latestEducational == null ? null
            : diagnoseSubmission(latestEducational);
        int hintCount = 0;
        if (!summary.accepted && summary.failedAttempts > 0) {
            List<ProblemVersionHint> authored = versionService.versionHints(version.getId());
            hintCount = Math.min(3, hintSources(authored, diagnosis).size());
        }
        int available = summary.accepted || summary.failedAttempts == 0 ? 0
            : Math.min(summary.failedAttempts, hintCount);
        LearningModels.NextProblemVO next = summary.accepted ? nextProblem(userId, version) : null;
        return new LearningModels.ProblemLearningVO(problemId, summary.masteryStatus,
            submissions.size(), summary.completedAttempts, summary.failedAttempts, summary.accepted,
            submissions.isEmpty() ? null : submissions.get(0).getId(),
            submissions.isEmpty() ? null : submissions.get(0).getStatus(), diagnosis,
            hintCount, available, summary.referenceUnlocked, summary.nextAction,
            summary.nextReviewAt, next, List.copyOf(summary.viewedHintLevels));
    }

    public LearningModels.HintVO hint(Long userId, Long problemId, int level) {
        if (level < 1 || level > 3) {
            throw new BizException(HttpStatus.BAD_REQUEST, "提示级别只能是 1 到 3");
        }
        ProblemVersion version = versionService.currentPublishedSlim(problemId);
        List<JudgeSubmission> submissions = userVersionSubmissions(userId, problemId, version.getId());
        AttemptSummary summary = summarize(submissions, version, userId);
        if (summary.accepted || summary.failedAttempts < level) {
            throw new BizException(HttpStatus.FORBIDDEN,
                summary.accepted ? "本题已经通过，可以直接完成巩固题" : "完成第 " + level + " 次有效作答后再查看这条提示");
        }
        JudgeSubmission latest = educational(submissions).get(0);
        LearningModels.DiagnosisVO diagnosis = diagnoseSubmission(latest);
        List<String> hints = hintSources(versionService.versionHints(version.getId()), diagnosis);
        String content = level <= hints.size() ? hints.get(level - 1) : fallbackHint(level, diagnosis.category());
        recordEvent(userId, problemId, version.getId(), latest.getId(), HINT_VIEWED, "level=" + level);
        return new LearningModels.HintVO(level, content);
    }

    public LearningModels.DashboardVO dashboard(Long userId) {
        return dashboardCache.getOrLoad(userId, () -> loadDashboard(userId));
    }

    private LearningModels.DashboardVO loadDashboard(Long userId) {
        LearningDashboardStats stats = statsMapper.dashboard(userId);
        if (stats == null) {
            stats = new LearningDashboardStats();
        }
        return new LearningModels.DashboardVO(Math.toIntExact(stats.getTotalStudied()),
            Math.toIntExact(stats.getMastered()), Math.toIntExact(stats.getNeedsReview()),
            Math.toIntExact(stats.getLearning()),
            List.of(), recommendations(userId));
    }

    /** 错因诊断只查询用户的代码未通过提交；AC、PENDING/JUDGING 和服务异常 SE 均不进入。 */
    public PageResult<LearningModels.RecentDiagnosisVO> diagnosisPage(Long userId, int pageNum, int pageSize,
                                                                      LocalDateTime startTime,
                                                                      LocalDateTime endTime, String keyword) {
        if (startTime != null && endTime != null && startTime.isAfter(endTime)) {
            throw new BizException(HttpStatus.BAD_REQUEST, "开始时间不能晚于结束时间");
        }
        int size = Math.min(Math.max(pageSize, 1), 50);
        int current = Math.max(pageNum, 1);
        String needle = StringUtils.hasText(keyword) ? keyword.trim().toLowerCase(Locale.ROOT) : null;
        if (!diagnosisSchema.available()) {
            return diagnosisPageCompatibility(userId, current, size, startTime, endTime, needle);
        }
        try {
            return diagnosisPageFromSchema(userId, current, size, startTime, endTime, needle);
        } catch (DataAccessException e) {
            if (!missingDiagnosisColumn(e)) {
                throw e;
            }
            if (schemaFallbackWarned.compareAndSet(false, true)) {
                log.warn("Diagnosis columns are not migrated yet; using compatibility queries: {}", e.getMessage());
            }
            return diagnosisPageCompatibility(userId, current, size, startTime, endTime, needle);
        }
    }

    private PageResult<LearningModels.RecentDiagnosisVO> diagnosisPageFromSchema(
            Long userId, int current, int size, LocalDateTime startTime,
            LocalDateTime endTime, String needle) {
        List<String> failureStatuses = new ArrayList<>(FAILURE_STATUSES);
        List<String> matchedStatuses = matchingDiagnosisStatuses(needle);
        String titlePattern = needle == null ? null : "%" + escapeLike(needle) + "%";
        long total = diagnosisQueryMapper.count(userId, failureStatuses, startTime, endTime,
            matchedStatuses, titlePattern);
        if (total == 0) {
            return new PageResult<>(List.of(), 0, size, current, 0);
        }
        int offset = Math.toIntExact(Math.min((long) (current - 1) * size, total));
        List<JudgeDiagnosisRow> rows = diagnosisQueryMapper.selectPage(userId, failureStatuses,
            startTime, endTime, matchedStatuses, titlePattern, size, offset);
        List<JudgeSubmission> summaries = rows.stream().map(LearningService::toSubmissionSummary).toList();
        Map<Long, String> titles = titlesBySubmission(summaries);
        List<Long> legacyDiagnoses = rows.stream()
            .filter(item -> item.getDiagnosisCategory() == null)
            .map(JudgeDiagnosisRow::getId).toList();
        Map<Long, List<JudgeCaseResult>> cases = caseResultsBySubmissionIds(legacyDiagnoses);
        List<LearningModels.RecentDiagnosisVO> records = rows.stream().map(row -> {
            LearningModels.DiagnosisVO diagnosis = row.getDiagnosisCategory() == null
                ? diagnosisService.diagnose(row.getStatus(), cases.getOrDefault(row.getId(), List.of()))
                : diagnosisService.stored(row.getStatus(), row.getDiagnosisCategory(), row.getDiagnosisCaseNo());
            return new LearningModels.RecentDiagnosisVO(row.getId(), row.getProblemId(),
                titles.get(row.getId()), row.getStatus(), row.getCreateTime(), diagnosis);
        }).toList();
        long pages = (total + size - 1) / size;
        return new PageResult<>(records, total, size, current, pages);
    }

    private PageResult<LearningModels.RecentDiagnosisVO> diagnosisPageCompatibility(
            Long userId, int current, int size, LocalDateTime startTime,
            LocalDateTime endTime, String needle) {
        QueryWrapper query = summarySubmissionQuery()
            .eq(JudgeSubmission::getUserId, userId)
            .in(JudgeSubmission::getStatus, FAILURE_STATUSES)
            .ge(JudgeSubmission::getCreateTime, startTime, startTime != null)
            .le(JudgeSubmission::getCreateTime, endTime, endTime != null)
            .orderBy(JudgeSubmission::getCreateTime, false)
            .orderBy(JudgeSubmission::getId, false);
        List<JudgeSubmission> submissions = submissionMapper.selectListByQuery(query);
        Map<Long, String> titles = titlesBySubmission(submissions);
        Map<Long, List<JudgeCaseResult>> cases = caseResultsBySubmissionIds(
            submissions.stream().map(JudgeSubmission::getId).toList());
        List<LearningModels.RecentDiagnosisVO> matched = new ArrayList<>();
        for (JudgeSubmission submission : submissions) {
            LearningModels.DiagnosisVO diagnosis = diagnosisService.diagnose(submission.getStatus(),
                cases.getOrDefault(submission.getId(), List.of()));
            String title = titles.get(submission.getId());
            if (needle != null && !matchesDiagnosis(needle, title, submission.getStatus(), diagnosis)) {
                continue;
            }
            matched.add(new LearningModels.RecentDiagnosisVO(submission.getId(), submission.getProblemId(),
                title, submission.getStatus(), submission.getCreateTime(), diagnosis));
        }
        long total = matched.size();
        int from = Math.min((current - 1) * size, matched.size());
        int to = Math.min(from + size, matched.size());
        long pages = total == 0 ? 0 : (total + size - 1) / size;
        return new PageResult<>(matched.subList(from, to), total, size, current, pages);
    }

    private List<String> matchingDiagnosisStatuses(String needle) {
        if (needle == null) {
            return List.of();
        }
        List<String> statuses = new ArrayList<>();
        for (String status : FAILURE_STATUSES) {
            LearningModels.DiagnosisVO diagnosis = diagnosisService.diagnose(status, List.of());
            if (matchesDiagnosis(needle, null, status, diagnosis)) {
                statuses.add(status);
            }
        }
        return statuses;
    }

    private static JudgeSubmission toSubmissionSummary(JudgeDiagnosisRow row) {
        JudgeSubmission submission = new JudgeSubmission();
        submission.setId(row.getId());
        submission.setUserId(row.getUserId());
        submission.setProblemId(row.getProblemId());
        submission.setProblemVersionId(row.getProblemVersionId());
        submission.setStatus(row.getStatus());
        submission.setCreateTime(row.getCreateTime());
        return submission;
    }

    private static boolean missingDiagnosisColumn(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            String message = current.getMessage();
            if (message != null && message.contains("diagnosis_category")) {
                return true;
            }
            if (current instanceof SQLException sql && (sql.getErrorCode() == 1054 || sql.getErrorCode() == 42122)) {
                return true;
            }
        }
        return false;
    }

    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static boolean matchesDiagnosis(String needle, String problemTitle, String status,
                                            LearningModels.DiagnosisVO diagnosis) {
        return contains(needle, problemTitle) || contains(needle, status)
            || contains(needle, diagnosis.category()) || contains(needle, diagnosis.title())
            || contains(needle, diagnosis.summary()) || contains(needle, diagnosis.suggestion());
    }

    private static boolean contains(String needle, String value) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    public void recordEvent(Long userId, Long problemId, Long problemVersionId, Long submissionId,
                            String eventType, String detail) {
        if (userId == null || problemId == null || !StringUtils.hasText(eventType)) {
            return;
        }
        LearningEvent event = new LearningEvent();
        event.setUserId(userId);
        event.setProblemId(problemId);
        event.setProblemVersionId(problemVersionId);
        event.setSubmissionId(submissionId);
        event.setEventType(eventType);
        event.setDetail(detail == null ? null : detail.length() > 500 ? detail.substring(0, 500) : detail);
        event.setCreateTime(LocalDateTime.now());
        eventMapper.insertSelective(event);
        dashboardCache.invalidateUserAfterCommit(userId);
    }

    private AttemptSummary summarize(List<JudgeSubmission> submissions, ProblemVersion version, Long userId) {
        List<JudgeSubmission> educational = educational(submissions);
        if (educational.isEmpty()) {
            String next = submissions.isEmpty() ? "先完成一次提交，平台会给出可解释的诊断"
                : "正在等待判题，结果出来后会自动生成诊断";
            return new AttemptSummary(0, 0, false, false, 0, "NOT_STARTED", next, null, Set.of());
        }
        int failed = (int) educational.stream()
            .filter(s -> FAILURE_STATUSES.contains(s.getStatus())).count();
        int runnableFailures = (int) educational.stream()
            .filter(s -> FAILURE_STATUSES.contains(s.getStatus()) && !JudgeStatus.CE.name().equals(s.getStatus()))
            .count();
        List<JudgeSubmission> accepted = educational.stream()
            .filter(s -> JudgeStatus.AC.name().equals(s.getStatus())).toList();
        boolean acceptedAny = !accepted.isEmpty();
        boolean referenceUnlocked = acceptedAny || (failed >= 2 && runnableFailures >= 1);
        List<LearningEvent> events = eventMapper.selectListByQuery(QueryWrapper.create()
            .eq(LearningEvent::getUserId, userId)
            .eq(LearningEvent::getProblemId, version.getProblemId())
            .eq(LearningEvent::getProblemVersionId, version.getId())
            .orderBy(LearningEvent::getId, true));
        Set<Integer> viewedHints = new LinkedHashSet<>();
        for (LearningEvent event : events) {
            if (HINT_VIEWED.equals(event.getEventType()) && event.getDetail() != null
                && event.getDetail().startsWith("level=")) {
                try {
                    viewedHints.add(Integer.parseInt(event.getDetail().substring(6)));
                } catch (NumberFormatException ignored) {
                    // 历史或手工事件不参与提示进度。
                }
            }
        }
        boolean assisted = events.stream().anyMatch(e -> HINT_VIEWED.equals(e.getEventType())
            || ANSWER_VIEWED.equals(e.getEventType()));
        String mastery;
        String nextAction;
        LocalDateTime reviewAt = null;
        if (acceptedAny) {
            JudgeSubmission latestAccepted = accepted.get(0);
            mastery = assisted ? "NEEDS_REVIEW" : "MASTERED";
            int days = assisted ? 3 : 7;
            reviewAt = (latestAccepted.getFinishedAt() == null
                ? latestAccepted.getCreateTime() : latestAccepted.getFinishedAt()).plusDays(days);
            nextAction = assisted ? "3 天后不看提示，独立重做一次以确认掌握" : "已完成独立通过，继续同知识点的下一题";
        } else if (failed > 0) {
            mastery = "LEARNING";
            nextAction = "阅读本次诊断和提示，修改代码后重新提交";
        } else {
            mastery = "NOT_STARTED";
            nextAction = "先完成一次提交，平台会给出可解释的诊断";
        }
        return new AttemptSummary(educational.size(), failed, acceptedAny, referenceUnlocked,
            Math.min(3, failed), mastery, nextAction, reviewAt, viewedHints);
    }

    private LearningModels.NextProblemVO nextProblem(Long userId, ProblemVersion current) {
        List<ProblemVersionTag> currentTags = versionService.versionTagRows(current.getId());
        if (!currentTags.isEmpty()) {
            Set<Long> solved = solvedVersionIds(userId);
            List<Long> tagIds = currentTags.stream().map(ProblemVersionTag::getTagId).toList();
            List<ProblemVersionTag> matches = versionTagMapper.selectListByQuery(QueryWrapper.create()
                .in(ProblemVersionTag::getTagId, tagIds));
            Set<Long> candidateVersionIds = new LinkedHashSet<>();
            for (ProblemVersionTag match : matches) {
                candidateVersionIds.add(match.getVersionId());
            }
            candidateVersionIds.remove(current.getId());
            if (!candidateVersionIds.isEmpty()) {
                List<ProblemVersion> candidates = versionMapper.selectListByQuery(QueryWrapper.create()
                    .select(ProblemVersion::getId, ProblemVersion::getProblemId,
                        ProblemVersion::getTitle, ProblemVersion::getDifficulty)
                    .in(ProblemVersion::getId, candidateVersionIds)
                    .eq(ProblemVersion::getStatus, ProblemVersion.PUBLISHED));
                ProblemVersion choice = candidates.stream()
                    .filter(v -> !solved.contains(v.getId()))
                    .min(Comparator.comparingInt(v -> Math.abs(v.getDifficulty() - current.getDifficulty())))
                    .orElse(null);
                if (choice != null) {
                    String tagName = currentTags.get(0).getTagName();
                    return new LearningModels.NextProblemVO(choice.getProblemId(), choice.getTitle(),
                        choice.getDifficulty(), "继续练习「" + tagName + "」");
                }
            }
            return recommendations(solved, 1).stream().findFirst().orElse(null);
        }
        return recommendations(solvedVersionIds(userId), 1).stream().findFirst().orElse(null);
    }

    private List<LearningModels.NextProblemVO> recommendations(Long userId) {
        return statsMapper.recommendations(userId, 3).stream()
            .map(LearningService::toRecommendation)
            .toList();
    }

    private List<LearningModels.NextProblemVO> recommendations(Long userId, int limit) {
        return recommendations(solvedVersionIds(userId), limit);
    }

    private List<LearningModels.NextProblemVO> recommendations(Set<Long> solved, int limit) {
        return versionMapper.selectListByQuery(QueryWrapper.create()
                .select(ProblemVersion::getId, ProblemVersion::getProblemId,
                    ProblemVersion::getTitle, ProblemVersion::getDifficulty)
                .eq(ProblemVersion::getStatus, ProblemVersion.PUBLISHED)
                .orderBy(ProblemVersion::getPublishedAt, false)
                .limit(30))
            .stream()
            .filter(v -> !solved.contains(v.getId()))
            .limit(limit)
            .map(LearningService::toRecommendation)
            .toList();
    }

    private static LearningModels.NextProblemVO toRecommendation(ProblemVersion version) {
        return new LearningModels.NextProblemVO(version.getProblemId(), version.getTitle(),
            version.getDifficulty(), version.getDifficulty() == 1
                ? "适合先建立独立通过的信心" : "继续积累独立作答与复盘证据");
    }

    private Set<Long> solvedVersionIds(Long userId) {
        return submissionMapper.selectListByQuery(summarySubmissionQuery()
                .eq(JudgeSubmission::getUserId, userId)
                .eq(JudgeSubmission::getStatus, JudgeStatus.AC.name()))
            .stream().map(JudgeSubmission::getProblemVersionId).filter(Objects::nonNull)
            .collect(java.util.stream.Collectors.toSet());
    }

    private LearningModels.DiagnosisVO diagnoseSubmission(JudgeSubmission submission) {
        if (JudgeStatus.AC.name().equals(submission.getStatus())) {
            return diagnosisService.diagnose(submission.getStatus(), List.of());
        }
        List<JudgeCaseResult> cases = caseResultMapper.selectListByQuery(QueryWrapper.create()
            .select(JudgeCaseResult::getCaseNo, JudgeCaseResult::getStatus)
            .eq(JudgeCaseResult::getSubmissionId, submission.getId())
            .orderBy(JudgeCaseResult::getCaseNo, true));
        return diagnosisService.diagnose(submission.getStatus(), cases);
    }

    private List<String> hintSources(List<ProblemVersionHint> authored,
                                     LearningModels.DiagnosisVO diagnosis) {
        List<String> result = new ArrayList<>();
        for (ProblemVersionHint hint : authored) {
            if (StringUtils.hasText(hint.getContent()) && result.size() < 3) {
                result.add(hint.getContent());
            }
        }
        String category = diagnosis == null ? "UNKNOWN" : diagnosis.category();
        for (int level = 1; level <= 3 && result.size() < 3; level++) {
            String generated = diagnosis == null ? fallbackHint(level, category)
                : level == 1 ? diagnosis.suggestion() : fallbackHint(level, category);
            if (StringUtils.hasText(generated) && !result.contains(generated)) {
                result.add(generated);
            }
        }
        return result;
    }

    private static String fallbackHint(int level, String category) {
        if (level == 2) {
            return switch (category) {
                case "WRONG_ANSWER" -> "把最小样例逐步写成状态变化表，确认每一步都与题面定义一致。";
                case "TIME_LIMIT" -> "先写出数据规模上限，再确认循环层数和每次操作是否会被重复执行。";
                case "MEMORY_LIMIT" -> "列出占用最大的数组或递归栈，判断哪些状态只依赖前一层，可以滚动保留。";
                case "RUNTIME_ERROR" -> "为所有下标、除数和递归出口写出边界条件，再测试空值和单元素输入。";
                case "COMPILE_ERROR" -> "从第一条错误开始修复，不要只看最后的汇总信息。";
                default -> "把题目拆成输入、状态、转移和输出四部分，逐项核对。";
            };
        }
        return level == 3 ? "如果仍无进展，先阅读已解锁的解题思路，遮挡代码并用自己的话复述算法，再独立重写。"
            : "先用题目样例复现问题，并只改动一个最可能的原因。";
    }

    private List<JudgeSubmission> userVersionSubmissions(Long userId, Long problemId, Long versionId) {
        return submissionMapper.selectListByQuery(summarySubmissionQuery()
            .eq(JudgeSubmission::getUserId, userId)
            .eq(JudgeSubmission::getProblemId, problemId)
            .eq(JudgeSubmission::getProblemVersionId, versionId)
            .orderBy(JudgeSubmission::getId, false));
    }

    private static QueryWrapper summarySubmissionQuery() {
        return QueryWrapper.create().select(JudgeSubmission::getId, JudgeSubmission::getUserId,
            JudgeSubmission::getProblemId, JudgeSubmission::getProblemVersionId,
            JudgeSubmission::getStatus, JudgeSubmission::getCreateTime, JudgeSubmission::getFinishedAt);
    }

    private Map<Long, String> titlesBySubmission(List<JudgeSubmission> submissions) {
        Set<Long> versionIds = submissions.stream().map(JudgeSubmission::getProblemVersionId)
            .filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        Map<Long, String> versionTitles = new java.util.HashMap<>();
        for (List<Long> chunk : chunks(versionIds, 500)) {
            for (ProblemVersion version : versionMapper.selectListByQuery(QueryWrapper.create()
                .select(ProblemVersion::getId, ProblemVersion::getTitle)
                .in(ProblemVersion::getId, chunk))) {
                versionTitles.put(version.getId(), version.getTitle());
            }
        }
        Set<Long> legacyProblemIds = submissions.stream()
            .filter(item -> item.getProblemVersionId() == null)
            .map(JudgeSubmission::getProblemId).collect(java.util.stream.Collectors.toSet());
        Map<Long, String> problemTitles = new java.util.HashMap<>();
        for (List<Long> chunk : chunks(legacyProblemIds, 500)) {
            for (Problem problem : problemMapper.selectListByQuery(QueryWrapper.create()
                .select(Problem::getId, Problem::getTitle).in(Problem::getId, chunk))) {
                problemTitles.put(problem.getId(), problem.getTitle());
            }
        }
        Map<Long, String> result = new java.util.HashMap<>();
        for (JudgeSubmission submission : submissions) {
            result.put(submission.getId(), submission.getProblemVersionId() == null
                ? problemTitles.get(submission.getProblemId()) : versionTitles.get(submission.getProblemVersionId()));
        }
        return result;
    }

    private Map<Long, List<JudgeCaseResult>> caseResultsBySubmissionIds(List<Long> submissionIds) {
        Map<Long, List<JudgeCaseResult>> result = new java.util.HashMap<>();
        for (List<Long> chunk : chunks(submissionIds, 500)) {
            List<JudgeCaseResult> rows = caseResultMapper.selectListByQuery(QueryWrapper.create()
                .select(JudgeCaseResult::getSubmissionId, JudgeCaseResult::getCaseNo, JudgeCaseResult::getStatus)
                .in(JudgeCaseResult::getSubmissionId, chunk)
                .orderBy(JudgeCaseResult::getCaseNo, true));
            for (JudgeCaseResult row : rows) {
                result.computeIfAbsent(row.getSubmissionId(), ignored -> new ArrayList<>()).add(row);
            }
        }
        return result;
    }

    private static List<List<Long>> chunks(Set<Long> ids, int size) {
        List<Long> values = new ArrayList<>(ids);
        List<List<Long>> result = new ArrayList<>();
        for (int from = 0; from < values.size(); from += size) {
            result.add(values.subList(from, Math.min(from + size, values.size())));
        }
        return result;
    }

    private static List<List<Long>> chunks(List<Long> ids, int size) {
        List<Long> values = ids.stream().distinct().toList();
        List<List<Long>> result = new ArrayList<>();
        for (int from = 0; from < values.size(); from += size) {
            result.add(values.subList(from, Math.min(from + size, values.size())));
        }
        return result;
    }

    private static List<JudgeSubmission> educational(List<JudgeSubmission> submissions) {
        return submissions.stream().filter(s -> JudgeStatus.AC.name().equals(s.getStatus())
            || FAILURE_STATUSES.contains(s.getStatus())).toList();
    }

    private record AttemptSummary(
        int completedAttempts,
        int failedAttempts,
        boolean accepted,
        boolean referenceUnlocked,
        int availableHintCount,
        String masteryStatus,
        String nextAction,
        LocalDateTime nextReviewAt,
        Set<Integer> viewedHintLevels
    ) {
    }
}
