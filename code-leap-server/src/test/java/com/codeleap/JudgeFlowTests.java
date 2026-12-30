package com.codeleap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.codeleap.common.BizException;
import com.codeleap.judge.GoJudgeClient;
import com.codeleap.judge.JudgeLanguage;
import com.codeleap.judge.JudgeService;
import com.codeleap.judge.JudgeDiagnosisSchema;
import com.codeleap.judge.JudgeSubmission;
import com.codeleap.judge.JudgeSubmissionMapper;
import com.codeleap.judge.JudgeSubmitRequest;
import com.codeleap.judge.JudgeSubmissionSummaryVO;
import com.codeleap.judge.JudgeTaskService;
import com.codeleap.judge.JudgeVO;
import com.codeleap.learning.LearningService;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.entity.ProblemTestCase;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.mapper.ProblemTestCaseMapper;
import com.codeleap.common.PageResult;
import com.codeleap.support.ProblemVersionTestSupport;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import(JudgeFlowTests.FakeJudgeConfig.class)
class JudgeFlowTests {

    private static final String CPP_SOLUTION =
        "class Solution { public: long long add(long long a, long long b) { return a + b; } };";

    @Autowired
    JudgeService judgeService;
    @Autowired
    ProblemMapper problemMapper;
    @Autowired
    ProblemTestCaseMapper testCaseMapper;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    FlakyJudgeClient judgeClient;
    @Autowired
    JudgeSubmissionMapper submissionMapper;
    @Autowired
    LearningService learningService;
    @Autowired
    JudgeDiagnosisSchema diagnosisSchema;

    @BeforeEach
    void cleanSubmissions() {
        jdbc.update("DELETE FROM judge_submission");
        judgeClient.reset();
    }

    @Test
    void submitReturnsIdAndWorkerFinishesAsAccepted() throws Exception {
        Problem problem = createProblem("A + B 判题测试");
        createTestCase(problem.getId());
        ProblemVersionTestSupport.publishCurrent(jdbc, problem.getId());

        Long id = judgeService.submit(1L, new JudgeSubmitRequest(problem.getId(), "cpp", CPP_SOLUTION));

        long deadline = System.nanoTime() + Duration.ofSeconds(8).toNanos();
        JudgeVO vo = judgeService.get(1L, id);
        while (isRunning(vo.status()) && System.nanoTime() < deadline) {
            Thread.sleep(100);
            vo = judgeService.get(1L, id);
        }

        assertEquals("AC", vo.status());
        assertEquals(3, vo.timeUsedMs());
        assertEquals(3, vo.memoryUsedKb());
        assertEquals(1, vo.cases().size());
        assertEquals("AC", vo.cases().get(0).status());
        assertEquals("SOLVED", jdbc.queryForObject(
            "SELECT diagnosis_category FROM judge_submission WHERE id = ?", String.class, id));
        assertThrows(BizException.class, () -> judgeService.get(2L, id));
    }

    @Test
    void rejectsUserProvidedEntrypointBeforeCreatingSubmission() {
        Problem problem = createProblem("禁止用户编写入口函数");
        createTestCase(problem.getId());
        ProblemVersionTestSupport.publishCurrent(jdbc, problem.getId());

        BizException error = assertThrows(BizException.class,
            () -> judgeService.submit(3L,
                new JudgeSubmitRequest(problem.getId(), "cpp", "int main() { return 0; }")));

        assertTrue(error.getMessage().contains("main"));
        assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM judge_submission", Long.class));
    }


    @Test
    void batchesTestCasesAndPersistsEveryCaseResult() throws Exception {
        Problem problem = createProblem("批量测试点");
        for (int i = 0; i < 10; i++) {
            createTestCase(problem.getId(), i + " " + (i + 1), String.valueOf(i * 2 + 1));
        }
        ProblemVersionTestSupport.publishCurrent(jdbc, problem.getId());

        Long id = judgeService.submit(6L, new JudgeSubmitRequest(problem.getId(), "cpp", CPP_SOLUTION));

        JudgeVO vo = waitUntilFinished(6L, id);
        assertEquals("AC", vo.status());
        assertEquals(10, vo.cases().size());
        assertTrue(vo.cases().stream().allMatch(item -> "AC".equals(item.status())));
        assertEquals(2, judgeClient.runBatchCalls.get());
    }

    @Test
    void wrongAnswersExposeInputsOutputsAndAFailureSummary() throws Exception {
        Problem problem = createProblem("错误答案输出对比");
        createTestCase(problem.getId(), "1 2", "3");
        createTestCase(problem.getId(), "2 3", "4");
        ProblemVersionTestSupport.publishCurrent(jdbc, problem.getId());
        judgeClient.reportOutput("5\n");

        Long id = judgeService.submit(8L, new JudgeSubmitRequest(problem.getId(), "cpp", CPP_SOLUTION));

        JudgeVO vo = waitUntilFinished(8L, id);
        assertEquals("WA", vo.status());
        assertEquals(2, vo.cases().size());
        assertEquals("1 2", vo.cases().get(0).input());
        assertEquals("5\n", vo.cases().get(0).actualOutput());
        assertEquals("3", vo.cases().get(0).expectedOutput());
        assertEquals("2 3", vo.cases().get(1).input());
        assertEquals("5\n", vo.cases().get(1).actualOutput());
        assertEquals("4", vo.cases().get(1).expectedOutput());
        assertEquals("本次已执行的测试点中有 2 个未通过："
            + "第 1 个测试点答案错误；第 2 个测试点答案错误", vo.errorMessage());
    }

    @Test
    void completesJudgingWhenDiagnosisMigrationHasNotRunYet() throws Exception {
        jdbc.execute("ALTER TABLE judge_submission DROP COLUMN diagnosis_category");
        jdbc.execute("ALTER TABLE judge_submission DROP COLUMN diagnosis_case_no");
        diagnosisSchema.invalidate();
        try {
            Problem problem = createProblem("未迁移诊断列时的判题");
            createTestCase(problem.getId());
            long versionId = ProblemVersionTestSupport.publishCurrent(jdbc, problem.getId());

            Long id = judgeService.submit(9L,
                new JudgeSubmitRequest(problem.getId(), "cpp", CPP_SOLUTION));
            JudgeVO vo = waitUntilFinished(9L, id);

            assertEquals("AC", vo.status());
            jdbc.update("""
                INSERT INTO judge_submission
                    (user_id, problem_id, problem_version_id, language, code, status, create_time)
                VALUES (?, ?, ?, 'cpp', 'int main(){}', 'WA', ?)
                """, 10L, problem.getId(), versionId, LocalDateTime.now());
            var diagnoses = learningService.diagnosisPage(10L, 1, 10, null, null, null);
            assertEquals(1, diagnoses.total());
            assertEquals("WRONG_ANSWER", diagnoses.records().get(0).diagnosis().category());
        } finally {
            jdbc.execute("ALTER TABLE judge_submission ADD COLUMN diagnosis_category VARCHAR(32)");
            jdbc.execute("ALTER TABLE judge_submission ADD COLUMN diagnosis_case_no INT");
            diagnosisSchema.invalidate();
        }
    }

    @Test
    void newSubmissionStaysBoundToPublishedSnapshotAfterDraftChanges() throws Exception {
        Problem problem = createProblem("发布快照隔离判题");
        createTestCase(problem.getId(), "1 2", "3");
        long versionId = ProblemVersionTestSupport.publishCurrent(jdbc, problem.getId());
        createTestCase(problem.getId(), "9 9", "18");

        Long id = judgeService.submit(5L, new JudgeSubmitRequest(problem.getId(), "cpp", CPP_SOLUTION));
        JudgeVO vo = waitUntilFinished(5L, id);

        assertEquals("AC", vo.status());
        assertEquals(1, vo.cases().size());
        assertEquals(versionId, submissionMapper.selectOneById(id).getProblemVersionId());
    }

    @Test
    void retriesAfterJudgeServiceError() throws Exception {
        Problem problem = createProblem("判题重试测试");
        createTestCase(problem.getId());
        ProblemVersionTestSupport.publishCurrent(jdbc, problem.getId());
        judgeClient.failCompileTimes(1);

        Long id = judgeService.submit(7L, new JudgeSubmitRequest(problem.getId(), "cpp", CPP_SOLUTION));

        JudgeVO vo = waitUntilFinished(7L, id);
        assertEquals("AC", vo.status());
        assertEquals(2, submissionMapper.selectOneById(id).getAttemptCount());
    }

    @Test
    void stopsAfterMaximumAttempts() throws Exception {
        Problem problem = createProblem("判题重试上限测试");
        createTestCase(problem.getId());
        ProblemVersionTestSupport.publishCurrent(jdbc, problem.getId());
        judgeClient.failCompileTimes(10);

        Long id = judgeService.submit(9L, new JudgeSubmitRequest(problem.getId(), "cpp", CPP_SOLUTION));

        JudgeVO vo = waitUntilFinished(9L, id);
        assertEquals("SE", vo.status());
        assertEquals(3, submissionMapper.selectOneById(id).getAttemptCount());
    }

    @Test
    void rejectsCorrectOutputWhenMeasuredResourcesExceedProblemLimits() throws Exception {
        Problem problem = createProblem("资源限制复核");
        jdbc.update("UPDATE problem SET time_limit_ms = 100, memory_limit_mb = 16 WHERE id = ?", problem.getId());
        createTestCase(problem.getId());
        ProblemVersionTestSupport.publishCurrent(jdbc, problem.getId());

        judgeClient.reportResourceUse(101_000_000L, 3072L);
        Long timeId = judgeService.submit(30L,
            new JudgeSubmitRequest(problem.getId(), "cpp", CPP_SOLUTION));
        JudgeVO timeResult = waitUntilFinished(30L, timeId);
        assertEquals("TLE", timeResult.status());
        assertTrue(timeResult.errorMessage().contains("100 ms"));

        judgeClient.reportResourceUse(1_000_000L, 17L * 1024 * 1024);
        Long memoryId = judgeService.submit(31L,
            new JudgeSubmitRequest(problem.getId(), "cpp", CPP_SOLUTION));
        JudgeVO memoryResult = waitUntilFinished(31L, memoryId);
        assertEquals("MLE", memoryResult.status());
        assertTrue(memoryResult.errorMessage().contains("16 MB"));
    }

    @Test
    void reclaimsExpiredLeaseFromDeadWorker() throws Exception {
        Problem problem = createProblem("过期租约测试");
        createTestCase(problem.getId());
        JudgeSubmission task = new JudgeSubmission();
        task.setUserId(8L);
        task.setProblemId(problem.getId());
        task.setLanguage("cpp");
        task.setCode("int main(){}");
        task.setStatus("JUDGING");
        task.setTimeUsedMs(0);
        task.setMemoryUsedKb(0);
        task.setCreateTime(LocalDateTime.now().minusSeconds(10));
        task.setStartedAt(LocalDateTime.now().minusSeconds(10));
        task.setLeaseOwner("dead-worker");
        task.setLeaseUntil(LocalDateTime.now().minusSeconds(1));
        task.setAttemptCount(1);
        submissionMapper.insertSelective(task);

        JudgeVO vo = waitUntilFinished(8L, task.getId());

        assertEquals("AC", vo.status());
        assertEquals(2, submissionMapper.selectOneById(task.getId()).getAttemptCount());
    }

    @Test
    void historyIsOwnedFilterableAndKeepsSourceOnlyInDetail() {
        Problem first = createProblem("提交历史题目一");
        Problem second = createProblem("提交历史题目二");
        Long ownFirst = insertSubmission(21L, first.getId(), "private-code-1", "AC", LocalDateTime.now().minusMinutes(2));
        Long ownSecond = insertSubmission(21L, second.getId(), "private-code-2", "WA", LocalDateTime.now().minusMinutes(1));
        Long anotherUser = insertSubmission(22L, first.getId(), "another-code", "TLE", LocalDateTime.now());

        PageResult<JudgeSubmissionSummaryVO> all = judgeService.history(21L, 1, 20, null);
        assertEquals(2, all.total());
        assertEquals(ownSecond, all.records().get(0).id());
        assertEquals("提交历史题目二", all.records().get(0).problemTitle());
        assertTrue(all.records().stream().noneMatch(item -> item.id().equals(anotherUser)));

        PageResult<JudgeSubmissionSummaryVO> filtered = judgeService.history(21L, 1, 20, first.getId());
        assertEquals(1, filtered.total());
        assertEquals(ownFirst, filtered.records().get(0).id());
        assertEquals("private-code-1", judgeService.get(21L, ownFirst).code());
        assertThrows(BizException.class, () -> judgeService.get(21L, anotherUser));

        problemMapper.deleteById(first.getId());
        assertNull(judgeService.history(21L, 1, 20, first.getId()).records().get(0).problemTitle());
    }

    private Long insertSubmission(Long userId, Long problemId, String code, String status, LocalDateTime createTime) {
        JudgeSubmission submission = new JudgeSubmission();
        submission.setUserId(userId);
        submission.setProblemId(problemId);
        submission.setLanguage("cpp");
        submission.setCode(code);
        submission.setStatus(status);
        submission.setTimeUsedMs(5);
        submission.setMemoryUsedKb(128);
        submission.setCreateTime(createTime);
        submission.setAttemptCount(1);
        submissionMapper.insertSelective(submission);
        return submission.getId();
    }

    private Problem createProblem(String title) {
        Problem problem = new Problem();
        problem.setTitle(title);
        problem.setDifficulty(1);
        problem.setProblemType("PROGRAMMING");
        problem.setTimeLimitMs(1000);
        problem.setMemoryLimitMb(256);
        problem.setCreateTime(LocalDateTime.now());
        problem.setUpdateTime(LocalDateTime.now());
        problem.setDeleted(0);
        problemMapper.insertSelective(problem);
        return problem;
    }

    private void createTestCase(Long problemId) {
        createTestCase(problemId, "1 2", "3");
    }

    private void createTestCase(Long problemId, String input, String output) {
        ProblemTestCase testCase = new ProblemTestCase();
        testCase.setProblemId(problemId);
        testCase.setInput(input);
        testCase.setOutput(output);
        testCase.setCreateTime(LocalDateTime.now());
        testCaseMapper.insertSelective(testCase);
    }

    private JudgeVO waitUntilFinished(Long userId, Long id) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        JudgeVO vo = judgeService.get(userId, id);
        while (isRunning(vo.status()) && System.nanoTime() < deadline) {
            Thread.sleep(100);
            vo = judgeService.get(userId, id);
        }
        return vo;
    }

    private static boolean isRunning(String status) {
        return "PENDING".equals(status) || "JUDGING".equals(status);
    }

    @TestConfiguration
    static class FakeJudgeConfig {

        @Bean
        @Primary
        FlakyJudgeClient fakeGoJudgeClient() {
            return new FlakyJudgeClient();
        }
    }

    static class FlakyJudgeClient extends GoJudgeClient {
        private final AtomicInteger compileFailuresRemaining = new AtomicInteger();
        final AtomicInteger runBatchCalls = new AtomicInteger();
        private volatile long reportedTimeNanos = 3_000_000L;
        private volatile long reportedMemoryBytes = 3072L;
        private volatile String reportedOutput;

        FlakyJudgeClient() {
            super("");
        }

        void reset() {
            compileFailuresRemaining.set(0);
            runBatchCalls.set(0);
            reportedTimeNanos = 3_000_000L;
            reportedMemoryBytes = 3072L;
            reportedOutput = null;
        }

        void failCompileTimes(int times) {
            compileFailuresRemaining.set(times);
        }

        void reportResourceUse(long timeNanos, long memoryBytes) {
            reportedTimeNanos = timeNanos;
            reportedMemoryBytes = memoryBytes;
        }

        void reportOutput(String output) {
            reportedOutput = output;
        }

        @Override
        public Result compile(JudgeLanguage language, String code) {
            if (compileFailuresRemaining.getAndUpdate(value -> Math.max(0, value - 1)) > 0) {
                return new Result("Internal Error", null, 0L, 0L, 0L, Map.of(), null);
            }
            return new Result("Accepted", 0, 1_000_000L, 1024L, 1_000_000L,
                Map.of("stdout", ""), Map.of("main", "test-file"));
        }

        @Override
        public Result run(JudgeLanguage language, String fileId, String code, String input,
                          int timeLimitMs, int memoryLimitMb, String expectedOutput) {
            return runBatch(language, fileId, code, List.of(new RunSpec(input, expectedOutput)),
                timeLimitMs, memoryLimitMb).get(0);
        }

        @Override
        public List<Result> runBatch(JudgeLanguage language, String fileId, String code,
                                     List<RunSpec> cases, int timeLimitMs, int memoryLimitMb) {
            runBatchCalls.incrementAndGet();
            List<Result> results = new ArrayList<>();
            for (RunSpec item : cases) {
                String stdout = reportedOutput == null ? item.expectedOutput() + "\n" : reportedOutput;
                results.add(new Result("Accepted", 0, reportedTimeNanos, reportedMemoryBytes, reportedTimeNanos,
                    Map.of("stdout", stdout, "stderr", ""), null));
            }
            return results;
        }

        @Override
        public void deleteFile(String fileId) {
        }
    }
}
