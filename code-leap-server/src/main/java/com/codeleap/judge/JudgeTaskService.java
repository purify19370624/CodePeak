package com.codeleap.judge;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import com.codeleap.common.FlexUpdates;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.entity.ProblemTestCase;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.mapper.ProblemTestCaseMapper;
import com.mybatisflex.core.query.QueryWrapper;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * 数据库队列 + 固定 worker。任务领取时写入租约，worker 定时续租；
 * 进程退出、网络异常或结果写库失败后，过期任务会被重新领取。
 */
@Service
public class JudgeTaskService {

    private static final Logger log = LoggerFactory.getLogger(JudgeTaskService.class);

    private final JudgeSubmissionMapper submissionMapper;
    private final ProblemMapper problemMapper;
    private final ProblemTestCaseMapper testCaseMapper;
    private final JudgeCaseResultMapper caseResultMapper;
    private final GoJudgeClient goJudgeClient;
    private final JudgeResultHandler resultHandler;
    private final MeterRegistry meterRegistry;
    private final Semaphore slots;
    private final ExecutorService executor;
    private final AtomicInteger threadNo = new AtomicInteger();
    private final ConcurrentHashMap.KeySetView<Long, Boolean> activeTasks = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);
    private final String instanceId = UUID.randomUUID().toString();
    private final Duration leaseDuration;
    private final int maxAttempts;
    private final long retryBackoffSeconds;
    private final int caseBatchSize;

    public JudgeTaskService(JudgeSubmissionMapper submissionMapper, ProblemMapper problemMapper,
                            ProblemTestCaseMapper testCaseMapper, GoJudgeClient goJudgeClient,
                            JudgeCaseResultMapper caseResultMapper, JudgeResultHandler resultHandler,
                            MeterRegistry meterRegistry,
                            @Value("${judge.parallelism:2}") int parallelism,
                            @Value("${judge.max-attempts:3}") int maxAttempts,
                            @Value("${judge.lease-seconds:180}") long leaseSeconds,
                            @Value("${judge.retry-backoff-seconds:5}") long retryBackoffSeconds,
                            @Value("${judge.case-batch-size:8}") int caseBatchSize) {
        this.submissionMapper = submissionMapper;
        this.problemMapper = problemMapper;
        this.testCaseMapper = testCaseMapper;
        this.caseResultMapper = caseResultMapper;
        this.goJudgeClient = goJudgeClient;
        this.resultHandler = resultHandler;
        this.meterRegistry = meterRegistry;
        int workers = Math.max(1, parallelism);
        this.slots = new Semaphore(workers);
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
        while (slots.tryAcquire()) {
            JudgeSubmission task;
            try {
                task = claim();
            } catch (Exception e) {
                slots.release();
                log.error("领取判题任务失败", e);
                return;
            }
            if (task == null) {
                slots.release();
                return;
            }
            try {
                executor.execute(() -> runTask(task));
            } catch (RejectedExecutionException e) {
                slots.release();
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
            slots.release();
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
            Problem problem = problemMapper.selectOneById(task.getProblemId());
            if (problem == null) {
                finish(task, JudgeStatus.SE, 0, 0, "题目不存在或已删除");
                return;
            }
            List<ProblemTestCase> cases = testCaseMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemTestCase::getProblemId, problem.getId())
                .orderBy(ProblemTestCase::getId, true));
            if (cases.isEmpty()) {
                finish(task, JudgeStatus.SE, 0, 0, "题目没有测试用例");
                return;
            }

            int timeLimitMs = language.effectiveTimeLimitMs(limit(problem.getTimeLimitMs(), 1000));
            int memoryLimitMb = language.effectiveMemoryLimitMb(limit(problem.getMemoryLimitMb(), 256));
            GoJudgeClient.Result compile = goJudgeClient.compile(language, task.getCode());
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
                    List<ProblemTestCase> batch = cases.subList(batchStart,
                        Math.min(batchStart + caseBatchSize, cases.size()));
                    List<GoJudgeClient.RunSpec> specs = batch.stream()
                        .map(item -> new GoJudgeClient.RunSpec(item.getInput(), item.getOutput()))
                        .toList();
                    List<GoJudgeClient.Result> results = goJudgeClient.runBatch(
                        language, fileId, task.getCode(), specs, timeLimitMs, memoryLimitMb);
                    List<JudgeResultHandler.CaseResult> judged = new java.util.ArrayList<>(batch.size());
                    for (int i = 0; i < results.size(); i++) {
                        JudgeResultHandler.CaseResult caseResult = resultHandler.judgeCase(
                            results.get(i), batch.get(i).getOutput(), batchStart + i + 1,
                            timeLimitMs, memoryLimitMb);
                        if (caseResult.status() == JudgeStatus.SE) {
                            throw new RetryableJudgeException(caseResult.message());
                        }
                        judged.add(caseResult);
                        maxTimeMs = Math.max(maxTimeMs, caseResult.timeMs());
                        maxMemoryKb = Math.max(maxMemoryKb, caseResult.memoryKb());
                    }
                    saveCaseResults(task.getId(), batchStart + 1, judged);
                    for (int i = 0; i < judged.size(); i++) {
                        JudgeResultHandler.CaseResult caseResult = judged.get(i);
                        if (caseResult.status() != JudgeStatus.AC) {
                            finish(task, caseResult.status(), maxTimeMs, maxMemoryKb, caseResult.message());
                            return;
                        }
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
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < results.size(); i++) {
            JudgeResultHandler.CaseResult result = results.get(i);
            JudgeCaseResult row = new JudgeCaseResult();
            row.setSubmissionId(submissionId);
            row.setCaseNo(firstCaseNo + i);
            row.setStatus(result.status().name());
            row.setTimeUsedMs(result.timeMs());
            row.setMemoryUsedKb(result.memoryKb());
            row.setMessage(truncate(result.message()));
            row.setCreateTime(now);
            caseResultMapper.insertSelective(row);
        }
    }

    private void finish(JudgeSubmission task, JudgeStatus status, int timeMs, int memoryKb, String message) {
        try {
            JudgeSubmission update = FlexUpdates.entity(JudgeSubmission.class, changes -> changes
                .set(JudgeSubmission::getStatus, status.name(), true)
                .set(JudgeSubmission::getTimeUsedMs, timeMs, true)
                .set(JudgeSubmission::getMemoryUsedKb, memoryKb, true)
                .set(JudgeSubmission::getErrorMessage, truncate(message), true)
                .set(JudgeSubmission::getLeaseOwner, null, true)
                .set(JudgeSubmission::getLeaseUntil, null, true)
                .set(JudgeSubmission::getNextAttemptAt, null, true)
                .set(JudgeSubmission::getFinishedAt, LocalDateTime.now(), true));
            int updated = submissionMapper.updateByQuery(update, true, QueryWrapper.create()
                .eq(JudgeSubmission::getId, task.getId())
                .eq(JudgeSubmission::getStatus, JudgeStatus.JUDGING.name())
                .eq(JudgeSubmission::getLeaseOwner, instanceId));
            if (updated == 0) {
                log.warn("判题结果写入时任务已不属于本实例：{}", task.getId());
            } else {
                resultCounter(status).increment();
            }
        } catch (Exception e) {
            // 保留 JUDGING，停止续租后由过期租约机制重新领取。
            log.error("更新判题结果失败：{}", task.getId(), e);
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
}
