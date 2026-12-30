package com.codeleap.judge;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import com.codeleap.common.FlexUpdates;
import com.codeleap.learning.LearningDashboardCacheService;
import com.codeleap.learning.LearningDiagnosisService;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.entity.ProblemTestCase;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.mapper.ProblemTestCaseMapper;
import com.codeleap.problem.version.ProblemVersion;
import com.codeleap.problem.version.ProblemVersionReferenceSolution;
import com.codeleap.problem.version.ProblemVersionReferenceSolutionMapper;
import com.codeleap.problem.version.ProblemVersionMapper;
import com.codeleap.problem.version.ProblemVersionTestCase;
import com.codeleap.recommendation.RecommendationChangeMarker;
import com.codeleap.problem.version.ProblemVersionTestCaseMapper;
import com.codeleap.problem.version.FullTemplateCatalog;
import com.mybatisflex.core.query.QueryWrapper;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 数据库队列 + 固定 worker。任务领取时写入租约，worker 定时续租；
 * 进程退出、网络异常或结果写库失败后，过期任务会被重新领取。
 */
@Service
@ConditionalOnProperty(name = "judge.worker.enabled", havingValue = "true", matchIfMissing = true)
public class JudgeTaskService {

    private static final Logger log = LoggerFactory.getLogger(JudgeTaskService.class);

    private final JudgeSubmissionMapper submissionMapper;
    private final ProblemMapper problemMapper;
    private final ProblemTestCaseMapper testCaseMapper;
    private final ProblemVersionMapper versionMapper;
    private final ProblemVersionTestCaseMapper versionTestCaseMapper;
    private final ProblemVersionReferenceSolutionMapper versionSolutionMapper;
    private final JudgeCaseResultMapper caseResultMapper;
    private final GoJudgeClient goJudgeClient;
    private final FullTemplateCatalog fullTemplateCatalog;
    private final JudgeResultHandler resultHandler;
    private final LearningDiagnosisService diagnosisService;
    private final JudgeResultCacheService resultCache;
    private final JudgeCompletionEventService completionEvents;
    private final LearningDashboardCacheService dashboardCache;
    private final RecommendationChangeMarker recommendationChangeMarker;
    private final JudgeAdmissionService admissionService;
    private final TransactionTemplate transactionTemplate;
    private final JudgeDiagnosisSchema diagnosisSchema;
    private final MeterRegistry meterRegistry;
    private final JudgeCapacityLimiter capacityLimiter;
    private final ExecutorService executor;
    private final AtomicInteger threadNo = new AtomicInteger();
    private final ConcurrentHashMap.KeySetView<Long, Boolean> activeTasks = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);
    private final AtomicBoolean diagnosisWarningLogged = new AtomicBoolean(false);
    private final String instanceId = UUID.randomUUID().toString();
    private final Duration leaseDuration;
    private final int maxAttempts;
    private final long retryBackoffSeconds;
    private final int caseBatchSize;

    public JudgeTaskService(JudgeSubmissionMapper submissionMapper, ProblemMapper problemMapper,
                            ProblemTestCaseMapper testCaseMapper, ProblemVersionMapper versionMapper,
                            ProblemVersionTestCaseMapper versionTestCaseMapper, GoJudgeClient goJudgeClient,
                            ProblemVersionReferenceSolutionMapper versionSolutionMapper,
                            FullTemplateCatalog fullTemplateCatalog,
                            JudgeCaseResultMapper caseResultMapper, JudgeResultHandler resultHandler,
                            LearningDiagnosisService diagnosisService,
                            JudgeResultCacheService resultCache,
                            JudgeCompletionEventService completionEvents,
                            LearningDashboardCacheService dashboardCache,
                            RecommendationChangeMarker recommendationChangeMarker,
                            JudgeAdmissionService admissionService,
                            PlatformTransactionManager transactionManager,
                            JudgeDiagnosisSchema diagnosisSchema,
                            MeterRegistry meterRegistry,
                            JudgeCapacityLimiter capacityLimiter,
                            @Value("${judge.worker.concurrency:${judge.parallelism:2}}") int parallelism,
                            @Value("${judge.max-attempts:3}") int maxAttempts,
                            @Value("${judge.lease-seconds:180}") long leaseSeconds,
                            @Value("${judge.retry-backoff-seconds:5}") long retryBackoffSeconds,
                            @Value("${judge.case-batch-size:8}") int caseBatchSize) {
        this.submissionMapper = submissionMapper;
        this.problemMapper = problemMapper;
        this.testCaseMapper = testCaseMapper;
        this.versionMapper = versionMapper;
        this.versionTestCaseMapper = versionTestCaseMapper;
        this.versionSolutionMapper = versionSolutionMapper;
        this.caseResultMapper = caseResultMapper;
        this.goJudgeClient = goJudgeClient;
        this.fullTemplateCatalog = fullTemplateCatalog;
        this.resultHandler = resultHandler;
        this.diagnosisService = diagnosisService;
        this.resultCache = resultCache;
        this.completionEvents = completionEvents;
        this.dashboardCache = dashboardCache;
        this.recommendationChangeMarker = recommendationChangeMarker;
        this.admissionService = admissionService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.diagnosisSchema = diagnosisSchema;
        this.meterRegistry = meterRegistry;
        this.capacityLimiter = capacityLimiter;
        int workers = Math.max(1, parallelism);
        this.maxAttempts = Math.max(1, maxAttempts);
        this.leaseDuration = Duration.ofSeconds(Math.max(30, leaseSeconds));
        this.retryBackoffSeconds = Math.max(1, retryBackoffSeconds);
        this.caseBatchSize = Math.min(Math.max(1, caseBatchSize), 32);
        this.executor = Executors.newFixedThreadPool(workers, runnable -> {
            Thread thread = new Thread(runnable, "judge-" + threadNo.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        Gauge.builder("judge.tasks.active", activeTasks, tasks -> tasks.size())
            .description("当前实例正在执行的判题任务数")
            .register(meterRegistry);
        Gauge.builder("judge.queue.pending", this, JudgeTaskService::pendingCount)
            .description("数据库中等待判题的任务数")
            .register(meterRegistry);
        Gauge.builder("judge.queue.oldest.pending.seconds", this, JudgeTaskService::oldestPendingSeconds)
            .description("最早等待任务已排队秒数")
            .register(meterRegistry);
    }

    /** 新提交写库后的提示。调度器持续查库，其他实例也能领取同一个队列。 */
    public void wakeUp() {
        // 调度方法每 500ms 检查一次数据库，这里保留调用点便于以后接入消息提示。
    }

    @Scheduled(fixedDelayString = "${judge.dispatch-interval-ms:500}")
    void dispatch() {
        if (shuttingDown.get()) {
            return;
        }
        while (capacityLimiter.tryAcquire()) {
            JudgeSubmission task;
            try {
                task = claim();
            } catch (Exception e) {
                capacityLimiter.release();
                log.error("领取判题任务失败", e);
                return;
            }
            if (task == null) {
                capacityLimiter.release();
                return;
            }
            try {
                executor.execute(() -> runTask(task));
            } catch (RejectedExecutionException e) {
                capacityLimiter.release();
                releaseAfterFailure(task, "判题服务正在停止，任务等待重新领取");
                return;
            }
        }
    }

    private void runTask(JudgeSubmission task) {
        activeTasks.add(task.getId());
        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            process(task);
        } finally {
            sample.stop(Timer.builder("judge.attempt.duration")
                .description("单次判题尝试耗时")
                .register(meterRegistry));
            activeTasks.remove(task.getId());
            capacityLimiter.release();
        }
    }

    private JudgeSubmission claim() {
        LocalDateTime now = LocalDateTime.now();
        for (int attempt = 0; attempt < 3; attempt++) {
            List<JudgeSubmission> candidates = submissionMapper.selectListByQuery(QueryWrapper.create()
                .and("((status = ? AND (next_attempt_at IS NULL OR next_attempt_at <= ?)) "
                        + "OR (status = ? AND lease_until < ?))",
                    JudgeStatus.PENDING.name(), now, JudgeStatus.JUDGING.name(), now)
                .orderBy(JudgeSubmission::getId, true)
                .limit(1));
            if (candidates.isEmpty()) {
                return null;
            }
            JudgeSubmission task = candidates.get(0);
            LocalDateTime leaseUntil = now.plus(leaseDuration);
            QueryWrapper condition = QueryWrapper.create()
                .eq(JudgeSubmission::getId, task.getId())
                .eq(JudgeSubmission::getStatus, task.getStatus());
            if (JudgeStatus.JUDGING.name().equals(task.getStatus())) {
                condition.eq(JudgeSubmission::getLeaseOwner, task.getLeaseOwner())
                    .eq(JudgeSubmission::getLeaseUntil, task.getLeaseUntil());
            } else {
                condition.and("(next_attempt_at IS NULL OR next_attempt_at <= ?)", now);
            }
            JudgeSubmission update = FlexUpdates.entity(JudgeSubmission.class, changes -> changes
                .set(JudgeSubmission::getStatus, JudgeStatus.JUDGING.name(), true)
                .set(JudgeSubmission::getStartedAt, now, true)
                .set(JudgeSubmission::getLeaseOwner, instanceId, true)
                .set(JudgeSubmission::getLeaseUntil, leaseUntil, true)
                .set(JudgeSubmission::getNextAttemptAt, null, true)
                .setRaw(JudgeSubmission::getAttemptCount, "attempt_count + 1", true));
            int updated = submissionMapper.updateByQuery(update, true, condition);
            if (updated == 1) {
                task.setStatus(JudgeStatus.JUDGING.name());
                task.setStartedAt(now);
                task.setLeaseOwner(instanceId);
                task.setLeaseUntil(leaseUntil);
                task.setAttemptCount((task.getAttemptCount() == null ? 0 : task.getAttemptCount()) + 1);
                admissionService.markJudging(task);
                return task;
            }
            // 其他实例刚领走了候选任务，再找下一条。
        }
        return null;
    }

    /** 只为本实例仍在执行的线程续租；线程意外退出后不会再延长租约。 */
    @Scheduled(fixedDelayString = "${judge.heartbeat-interval-ms:30000}")
    void heartbeat() {
        if (activeTasks.isEmpty() || shuttingDown.get()) {
            return;
        }
        try {
            JudgeSubmission update = FlexUpdates.entity(JudgeSubmission.class, changes -> changes
                .set(JudgeSubmission::getLeaseUntil, LocalDateTime.now().plus(leaseDuration), true));
            submissionMapper.updateByQuery(update, true, QueryWrapper.create()
                .in(JudgeSubmission::getId, activeTasks)
                .eq(JudgeSubmission::getStatus, JudgeStatus.JUDGING.name())
                .eq(JudgeSubmission::getLeaseOwner, instanceId));
        } catch (Exception e) {
            log.warn("刷新判题租约失败", e);
        }
    }

    /** 多次领取后仍停在执行态的过期任务直接结束，避免无限重试。 */
    @Scheduled(fixedDelayString = "${judge.reap-interval-ms:30000}")
    void failExpiredAtMaxAttempts() {
        if (shuttingDown.get()) {
            return;
        }
        try {
            JudgeSubmission update = FlexUpdates.entity(JudgeSubmission.class, changes -> changes
                .set(JudgeSubmission::getStatus, JudgeStatus.SE.name(), true)
                .set(JudgeSubmission::getErrorMessage, "判题服务异常，已达到最大重试次数", true)
                .set(JudgeSubmission::getLeaseOwner, null, true)
                .set(JudgeSubmission::getLeaseUntil, null, true)
                .set(JudgeSubmission::getFinishedAt, LocalDateTime.now(), true));
            int updated = submissionMapper.updateByQuery(update, true, QueryWrapper.create()
                .eq(JudgeSubmission::getStatus, JudgeStatus.JUDGING.name())
                .lt(JudgeSubmission::getLeaseUntil, LocalDateTime.now())
                .ge(JudgeSubmission::getAttemptCount, maxAttempts));
            if (updated > 0) {
                resultCounter(JudgeStatus.SE).increment(updated);
            }
        } catch (Exception e) {
            log.warn("回收超过重试次数的判题任务失败", e);
        }
    }

    private void process(JudgeSubmission task) {
        try {
            clearCaseResults(task.getId());
            JudgeLanguage language = JudgeLanguage.fromKey(task.getLanguage());
            JudgeTarget target = judgeTarget(task);
            if (target == null) {
                finish(task, JudgeStatus.SE, 0, 0, "题目版本不存在或已下架");
                return;
            }
            List<RunCase> cases = target.cases();
            if (cases.isEmpty()) {
                finish(task, JudgeStatus.SE, 0, 0, "题目没有测试用例");
                return;
            }

            int timeLimitMs = language.effectiveTimeLimitMs(limit(target.timeLimitMs(), 1000));
            int memoryLimitMb = language.effectiveMemoryLimitMb(limit(target.memoryLimitMb(), 256));
            String sourceCode = JudgeCodePreparer.prepare(language, task.getCode(),
                completeTemplate(target, language));
            GoJudgeClient.Result compile = goJudgeClient.compile(language, sourceCode);
            if (resultHandler.isSandboxError(compile.status())) {
                throw new RetryableJudgeException("判题服务编译阶段异常");
            }
            if (!"Accepted".equals(compile.status())) {
                finish(task, JudgeStatus.CE, 0, 0, resultHandler.compileError(compile));
                return;
            }

            String fileId = null;
            if (language.artifactName() != null) {
                fileId = compile.fileIds() == null ? null : compile.fileIds().get(language.artifactName());
                if (fileId == null) {
                    throw new RetryableJudgeException("编译产物缺失");
                }
            }

            int maxTimeMs = 0;
            int maxMemoryKb = 0;
            try {
                for (int batchStart = 0; batchStart < cases.size(); batchStart += caseBatchSize) {
                    List<RunCase> batch = cases.subList(batchStart,
                        Math.min(batchStart + caseBatchSize, cases.size()));
                    List<GoJudgeClient.RunSpec> specs = batch.stream()
                        .map(item -> new GoJudgeClient.RunSpec(item.input(), item.output()))
                        .toList();
                    List<GoJudgeClient.Result> results = goJudgeClient.runBatch(
                        language, fileId, sourceCode, specs, timeLimitMs, memoryLimitMb);
                    List<JudgeResultHandler.CaseResult> judged = new java.util.ArrayList<>(batch.size());
                    for (int i = 0; i < results.size(); i++) {
                        JudgeResultHandler.CaseResult caseResult = resultHandler.judgeCase(
                            results.get(i), batch.get(i).input(), batch.get(i).output(), batchStart + i + 1,
                            timeLimitMs, memoryLimitMb);
                        if (caseResult.status() == JudgeStatus.SE) {
                            throw new RetryableJudgeException(caseResult.message());
                        }
                        judged.add(caseResult);
                        maxTimeMs = Math.max(maxTimeMs, caseResult.timeMs());
                        maxMemoryKb = Math.max(maxMemoryKb, caseResult.memoryKb());
                    }
                    saveCaseResults(task.getId(), batchStart + 1, judged);
                    List<JudgeResultHandler.CaseResult> failures = new java.util.ArrayList<>();
                    for (int i = 0; i < judged.size(); i++) {
                        JudgeResultHandler.CaseResult caseResult = judged.get(i);
                        if (caseResult.status() != JudgeStatus.AC) {
                            failures.add(caseResult);
                        }
                    }
                    if (!failures.isEmpty()) {
                        finish(task, failures.get(0).status(), maxTimeMs, maxMemoryKb,
                            failureMessage(failures), nextFailedCaseNo(judged, batchStart));
                        return;
                    }
                }
                finish(task, JudgeStatus.AC, maxTimeMs, maxMemoryKb, null);
            } finally {
                if (fileId != null) {
                    goJudgeClient.deleteFile(fileId);
                }
            }
        } catch (RetryableJudgeException e) {
            releaseAfterFailure(task, e.getMessage());
        } catch (Exception e) {
            if (shuttingDown.get() || Thread.currentThread().isInterrupted()) {
                releaseAfterFailure(task, "判题服务正在停止，任务等待重新领取");
                return;
            }
            log.error("判题任务失败：{}", task.getId(), e);
            releaseAfterFailure(task, "判题服务异常，请稍后重试");
        }
    }

    /** 新提交固定读取版本快照；历史无版本提交保留工作副本回退，便于无损迁移。 */
    private String completeTemplate(JudgeTarget target, JudgeLanguage language) {
        String template = fullTemplateCatalog.completeTemplate(target.problemId(), language.key());
        if (template != null || target.versionId() == null) {
            return template;
        }
        ProblemVersionReferenceSolution solution = versionSolutionMapper.selectOneByQuery(QueryWrapper.create()
            .eq(ProblemVersionReferenceSolution::getVersionId, target.versionId())
            .eq(ProblemVersionReferenceSolution::getLanguage, language.key()));
        return solution != null && JudgeCodePreparer.hasHarness(language, solution.getCode())
            ? solution.getCode() : null;
    }

    private JudgeTarget judgeTarget(JudgeSubmission task) {
        if (task.getProblemVersionId() != null) {
            ProblemVersion version = versionMapper.selectOneById(task.getProblemVersionId());
            if (version == null) {
                return null;
            }
            List<RunCase> cases = versionTestCaseMapper.selectListByQuery(QueryWrapper.create()
                    .eq(ProblemVersionTestCase::getVersionId, version.getId())
                    .orderBy(ProblemVersionTestCase::getCaseNo, true))
                .stream().map(item -> new RunCase(item.getInput(), item.getOutput())).toList();
            return new JudgeTarget(version.getProblemId(), version.getId(), version.getTimeLimitMs(),
                version.getMemoryLimitMb(), cases);
        }
        Problem problem = problemMapper.selectOneById(task.getProblemId());
        if (problem == null) {
            return null;
        }
        List<RunCase> cases = testCaseMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemTestCase::getProblemId, problem.getId())
                .orderBy(ProblemTestCase::getId, true))
            .stream().map(item -> new RunCase(item.getInput(), item.getOutput())).toList();
        return new JudgeTarget(problem.getId(), problem.getPublishedVersionId(), problem.getTimeLimitMs(),
            problem.getMemoryLimitMb(), cases);
    }

    private void releaseAfterFailure(JudgeSubmission task, String message) {
        if (task.getAttemptCount() != null && task.getAttemptCount() >= maxAttempts) {
            finish(task, JudgeStatus.SE, 0, 0, message);
            return;
        }
        long delay = shuttingDown.get() ? 0 : retryBackoffSeconds * Math.max(1, task.getAttemptCount());
        try {
            JudgeSubmission update = FlexUpdates.entity(JudgeSubmission.class, changes -> changes
                .set(JudgeSubmission::getStatus, JudgeStatus.PENDING.name(), true)
                .set(JudgeSubmission::getStartedAt, null, true)
                .set(JudgeSubmission::getLeaseOwner, null, true)
                .set(JudgeSubmission::getLeaseUntil, null, true)
                .set(JudgeSubmission::getNextAttemptAt, LocalDateTime.now().plusSeconds(delay), true)
                .set(JudgeSubmission::getErrorMessage, truncate(message), true));
            int updated = submissionMapper.updateByQuery(update, true, QueryWrapper.create()
                .eq(JudgeSubmission::getId, task.getId())
                .eq(JudgeSubmission::getStatus, JudgeStatus.JUDGING.name())
                .eq(JudgeSubmission::getLeaseOwner, instanceId));
            if (updated == 0) {
                log.warn("判题任务重排时租约已失效：{}", task.getId());
            } else {
                admissionService.markPending(task);
            }
        } catch (Exception e) {
            log.error("判题任务重排失败，等待租约过期后回收：{}", task.getId(), e);
        }
    }

    private void clearCaseResults(Long submissionId) {
        caseResultMapper.deleteByQuery(QueryWrapper.create()
            .eq(JudgeCaseResult::getSubmissionId, submissionId));
    }

    private void saveCaseResults(Long submissionId, int firstCaseNo,
                                 List<JudgeResultHandler.CaseResult> results) {
        if (results.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        java.util.ArrayList<JudgeCaseResult> rows = new java.util.ArrayList<>(results.size());
        for (int i = 0; i < results.size(); i++) {
            JudgeResultHandler.CaseResult result = results.get(i);
            JudgeCaseResult row = new JudgeCaseResult();
            row.setSubmissionId(submissionId);
            row.setCaseNo(firstCaseNo + i);
            row.setStatus(result.status().name());
            row.setTimeUsedMs(result.timeMs());
            row.setMemoryUsedKb(result.memoryKb());
            row.setMessage(truncate(result.message()));
            row.setCaseInput(result.input());
            row.setActualOutput(result.actualOutput());
            row.setExpectedOutput(result.expectedOutput());
            row.setCreateTime(now);
            rows.add(row);
        }
        caseResultMapper.insertRows(rows);
    }

    private static String failureMessage(List<JudgeResultHandler.CaseResult> failures) {
        if (failures.size() == 1) {
            return failures.get(0).message();
        }
        return "本次已执行的测试点中有 " + failures.size() + " 个未通过："
            + failures.stream().map(JudgeResultHandler.CaseResult::message)
                .collect(java.util.stream.Collectors.joining("；"));
    }

    private static int nextFailedCaseNo(List<JudgeResultHandler.CaseResult> judged, int batchStart) {
        for (int i = 0; i < judged.size(); i++) {
            if (judged.get(i).status() != JudgeStatus.AC) {
                return batchStart + i + 1;
            }
        }
        return batchStart + 1;
    }

    private void finish(JudgeSubmission task, JudgeStatus status, int timeMs, int memoryKb, String message) {
        finish(task, status, timeMs, memoryKb, message, null);
    }

    private void finish(JudgeSubmission task, JudgeStatus status, int timeMs, int memoryKb, String message,
                        Integer failedCaseNo) {
        LocalDateTime finishedAt = LocalDateTime.now();
        try {
            Boolean persisted = transactionTemplate.execute(tx -> {
                JudgeSubmission update = FlexUpdates.entity(JudgeSubmission.class, changes -> changes
                    .set(JudgeSubmission::getStatus, status.name(), true)
                    .set(JudgeSubmission::getTimeUsedMs, timeMs, true)
                    .set(JudgeSubmission::getMemoryUsedKb, memoryKb, true)
                    .set(JudgeSubmission::getErrorMessage, truncate(message), true)
                    .set(JudgeSubmission::getLeaseOwner, null, true)
                    .set(JudgeSubmission::getLeaseUntil, null, true)
                    .set(JudgeSubmission::getNextAttemptAt, null, true)
                    .set(JudgeSubmission::getFinishedAt, finishedAt, true));
                int rows = submissionMapper.updateByQuery(update, true, QueryWrapper.create()
                    .eq(JudgeSubmission::getId, task.getId())
                    .eq(JudgeSubmission::getStatus, JudgeStatus.JUDGING.name())
                    .eq(JudgeSubmission::getLeaseOwner, instanceId));
                if (rows == 0) {
                    return false;
                }
                // Keep the legacy display columns populated for older API consumers. AI diagnosis
                // itself is represented only by ai_diagnosis_task and never reads these columns.
                recordDiagnosis(task.getId(), status, failedCaseNo);
                // 与判题结果同一事务：提交事务回滚时不会留下虚假的学情变更标记。
                recommendationChangeMarker.markChanged(task.getUserId());
                return true;
            });
            if (!Boolean.TRUE.equals(persisted)) {
                log.warn("Judge result ignored because task lease changed: {}", task.getId());
                return;
            }
            resultCounter(status).increment();
            admissionService.markFinished(task);
            dashboardCache.invalidateUserAfterCommit(task.getUserId());
            publishCompletion(task, status, timeMs, memoryKb, message, finishedAt);
        } catch (Exception e) {
            // The transaction rolled back both the result and task. Lease recovery will retry judging.
            log.error("Unable to persist judge result: {}", task.getId(), e);
        }
    }

    private void recordDiagnosis(Long submissionId, JudgeStatus status, Integer failedCaseNo) {
        if (!diagnosisSchema.available()) {
            return;
        }
        try {
            submissionMapper.updateDiagnosis(submissionId, diagnosisService.categoryFor(status.name()),
                failedCaseNo);
        } catch (Exception e) {
            if (diagnosisWarningLogged.compareAndSet(false, true)) {
                log.warn("Diagnosis columns are not migrated yet; judge results remain available: {}",
                    e.getMessage());
            }
        }
    }

    private void publishCompletion(JudgeSubmission task, JudgeStatus status, int timeMs, int memoryKb,
                                   String message, LocalDateTime finishedAt) {
        try {
            task.setStatus(status.name());
            task.setTimeUsedMs(timeMs);
            task.setMemoryUsedKb(memoryKb);
            task.setErrorMessage(truncate(message));
            task.setFinishedAt(finishedAt);
            List<JudgeCaseResultVO> cases = caseResultMapper.selectListByQuery(QueryWrapper.create()
                    .eq(JudgeCaseResult::getSubmissionId, task.getId())
                    .orderBy(JudgeCaseResult::getCaseNo, true))
                .stream().map(JudgeCaseResultVO::of).toList();
            resultCache.put(task.getUserId(), JudgeVO.of(task, cases));
            completionEvents.publish(task.getUserId(), task.getId());
        } catch (Exception e) {
            log.warn("Unable to publish completed judge result {}: {}", task.getId(), e.getMessage());
        }
    }

    private static int limit(Integer value, int fallback) {
        return value == null || value <= 0 ? fallback : value;
    }

    private double pendingCount() {
        try {
            return submissionMapper.selectCountByQuery(QueryWrapper.create()
                .eq(JudgeSubmission::getStatus, JudgeStatus.PENDING.name()));
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    private double oldestPendingSeconds() {
        try {
            JudgeSubmission oldest = submissionMapper.selectListByQuery(QueryWrapper.create()
                .eq(JudgeSubmission::getStatus, JudgeStatus.PENDING.name())
                .orderBy(JudgeSubmission::getCreateTime, true)
                .limit(1))
                .stream().findFirst().orElse(null);
            if (oldest == null || oldest.getCreateTime() == null) {
                return 0;
            }
            return Math.max(0, Duration.between(oldest.getCreateTime(), LocalDateTime.now()).toMillis() / 1000.0);
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    private Counter resultCounter(JudgeStatus status) {
        return Counter.builder("judge.submissions.completed")
            .description("进入终态的判题提交数")
            .tag("status", status.name())
            .register(meterRegistry);
    }

    private static String truncate(String value) {
        if (value == null || value.length() <= 4096) {
            return value;
        }
        return value.substring(0, 4096) + "\n...(已截断)";
    }

    @PreDestroy
    void shutdown() {
        shuttingDown.set(true);
        executor.shutdownNow();
    }

    private static final class RetryableJudgeException extends RuntimeException {
        private RetryableJudgeException(String message) {
            super(message);
        }
    }

    private record RunCase(String input, String output) {
    }

    private record JudgeTarget(Long problemId, Long versionId, Integer timeLimitMs, Integer memoryLimitMb,
                               List<RunCase> cases) {
    }
}
