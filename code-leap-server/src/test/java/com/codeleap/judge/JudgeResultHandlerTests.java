package com.codeleap.judge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

class JudgeResultHandlerTests {

    private final JudgeResultHandler handler = new JudgeResultHandler();

    @Test
    void acceptsOutputWithTrailingSpacesBlankLinesAndCrlf() {
        GoJudgeClient.Result result = result("Accepted", 0, 3_000_000L, 2048L, Map.of("stdout", "3 4  \r\n\r\n"));

        JudgeResultHandler.CaseResult caseResult = handler.judgeCase(result, "3 4\n", 1, 1000, 256);

        assertEquals(JudgeStatus.AC, caseResult.status());
        assertEquals(3, caseResult.timeMs());
        assertEquals(2, caseResult.memoryKb());
    }

    @Test
    void wrongAnswerDoesNotLeakOutput() {
        GoJudgeClient.Result result = result("Accepted", 0, 1_000_000L, 1024L, Map.of("stdout", "5"));

        JudgeResultHandler.CaseResult caseResult = handler.judgeCase(result, "3", 2, 1000, 256);

        assertEquals(JudgeStatus.WA, caseResult.status());
        assertFalse(caseResult.message().contains("5"));
        assertTrue(caseResult.message().contains("第 2 个测试点"));
    }

    @Test
    void mapsSandboxStatuses() {
        assertEquals(JudgeStatus.TLE, handler.judgeCase(result("Time Limit Exceeded", null, 0L, 0L, Map.of()), "1", 1, 1000, 256).status());
        assertEquals(JudgeStatus.MLE, handler.judgeCase(result("Memory Limit Exceeded", null, 0L, 0L, Map.of()), "1", 1, 1000, 256).status());
        assertEquals(JudgeStatus.OLE, handler.judgeCase(result("Output Limit Exceeded", null, 0L, 0L, Map.of()), "1", 1, 1000, 256).status());
        assertEquals(JudgeStatus.RE, handler.judgeCase(result("Signalled", 11, 0L, 0L, Map.of()), "1", 1, 1000, 256).status());
        assertEquals(JudgeStatus.RE, handler.judgeCase(result("Dangerous Syscall", null, 0L, 0L, Map.of()), "1", 1, 1000, 256).status());
        assertEquals(JudgeStatus.SE, handler.judgeCase(result("Internal Error", null, 0L, 0L, Map.of()), "1", 1, 1000, 256).status());
    }

    @Test
    void detectsTruncatedOutputEvenWhenJudgeReportsTimeoutOrMemory() {
        int overLimit = (int) GoJudgeClient.outputLimitFor("3") + 1;
        GoJudgeClient.Result result = result("Time Limit Exceeded", 9, 1_000_000L, 1024L,
            Map.of("stdout", "a".repeat(overLimit)));

        JudgeResultHandler.CaseResult judged = handler.judgeCase(result, "3", 4, 1000, 256);

        assertEquals(JudgeStatus.OLE, judged.status());
        assertTrue(judged.message().contains("输出超过限制"));
    }

    @Test
    void reportedTimeUsesTheLongerOfCpuAndElapsedTime() {
        GoJudgeClient.Result result = new GoJudgeClient.Result("Accepted", 0,
            1_000_000L, 1024L, 25_000_000L, Map.of("stdout", "3"), null);

        assertEquals(25, handler.judgeCase(result, "3", 1, 1000, 256).timeMs());
    }

    @Test
    void correctOutputStillFailsWhenMeasuredTimeExceedsLimit() {
        GoJudgeClient.Result result = result("Accepted", 0, 15_000_000L, 1024L, Map.of("stdout", "3"));

        JudgeResultHandler.CaseResult judged = handler.judgeCase(result, "3", 2, 10, 256);

        assertEquals(JudgeStatus.TLE, judged.status());
        assertTrue(judged.message().contains("10 ms"));
    }

    @Test
    void correctOutputStillFailsWhenMeasuredMemoryExceedsLimit() {
        GoJudgeClient.Result result = result("Accepted", 0, 1_000_000L,
            2L * 1024 * 1024 + 1, Map.of("stdout", "3"));

        JudgeResultHandler.CaseResult judged = handler.judgeCase(result, "3", 3, 1000, 2);

        assertEquals(JudgeStatus.MLE, judged.status());
        assertTrue(judged.message().contains("2 MB"));
    }

    @Test
    void exactTimeAndMemoryLimitsRemainAccepted() {
        GoJudgeClient.Result result = result("Accepted", 0, 10_000_000L,
            2L * 1024 * 1024, Map.of("stdout", "3"));

        assertEquals(JudgeStatus.AC, handler.judgeCase(result, "3", 1, 10, 2).status());
    }

    @Test
    void compileErrorUsesStderr() {
        GoJudgeClient.Result result = result("Nonzero Exit Status", 1, 0L, 0L,
            Map.of("stderr", "main.cpp:1: error: expected ';'"));

        assertTrue(handler.compileError(result).contains("expected ';'"));
        assertFalse(handler.isSandboxError(result.status()));
        assertTrue(handler.isSandboxError("File Error"));
    }

    private static GoJudgeClient.Result result(String status, Integer exitStatus, Long time, Long memory,
                                               Map<String, String> files) {
        return new GoJudgeClient.Result(status, exitStatus, time, memory, time, files, null);
    }
}
