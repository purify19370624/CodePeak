package com.codeleap.judge;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 把 go-judge 的原始结果翻译成业务状态，并比较输出。 */
@Component
public class JudgeResultHandler {

    private static final Logger log = LoggerFactory.getLogger(JudgeResultHandler.class);
    private static final int MAX_MESSAGE = 4096;
    static final int MAX_CASE_TEXT_LENGTH = 8192;
    private static final String OUTPUT_TRUNCATED = "\n...(已截断)";

    public boolean isSandboxError(String goStatus) {
        return goStatus == null || "Internal Error".equals(goStatus) || "File Error".equals(goStatus)
            || "Dangerous Syscall".equals(goStatus);
    }

    public String compileError(GoJudgeClient.Result result) {
        String detail = output(result.files(), "stderr");
        if (detail.isBlank()) {
            detail = output(result.files(), "stdout");
        }
        if (detail.isBlank()) {
            detail = "编译失败（" + result.status() + "）";
        }
        return truncate(detail);
    }

    public CaseResult judgeCase(GoJudgeClient.Result result, String expected, int caseNo,
                                int timeLimitMs, int memoryLimitMb) {
        return judgeCase(result, null, expected, caseNo, timeLimitMs, memoryLimitMb);
    }

    public CaseResult judgeCase(GoJudgeClient.Result result, String input, String expected, int caseNo,
                                int timeLimitMs, int memoryLimitMb) {
        long cpuTime = result.time() == null ? 0 : result.time();
        long runTime = result.runTime() == null ? 0 : result.runTime();
        int timeMs = toInt(Math.max(cpuTime, runTime) / 1_000_000L);
        int memoryKb = toInt((result.memory() == null ? 0 : result.memory()) / 1024L);
        String status = result.status();
        if (status == null) {
            return new CaseResult(JudgeStatus.SE, timeMs, memoryKb, "判题服务返回异常");
        }
        if ("Internal Error".equals(status) || "File Error".equals(status)) {
            log.error("go-judge 内部错误：{} case={}", status, caseNo);
            return new CaseResult(JudgeStatus.SE, timeMs, memoryKb, "判题服务返回异常");
        }
        String stdout = output(result.files(), "stdout");
        if (stdout.getBytes(StandardCharsets.UTF_8).length > GoJudgeClient.outputLimitFor(expected)) {
            return outputLimitExceeded(caseNo, timeMs, memoryKb);
        }
        // go-judge 通常会在沙箱内终止超限程序；业务层再校验一次，避免上游返回
        // Accepted 时绕过题目的时间和内存限制。
        if (exceedsTimeLimit(result, timeLimitMs)) {
            return new CaseResult(JudgeStatus.TLE, timeMs, memoryKb,
                "第 " + caseNo + " 个测试点运行时间超过限制（" + timeLimitMs + " ms）");
        }
        if (exceedsMemoryLimit(result, memoryLimitMb)) {
            return new CaseResult(JudgeStatus.MLE, timeMs, memoryKb,
                "第 " + caseNo + " 个测试点内存占用超过限制（" + memoryLimitMb + " MB）");
        }
        return switch (status) {
            case "Accepted" -> {
                if (result.exitStatus() != null && result.exitStatus() != 0) {
                    yield runtimeError(caseNo, result.exitStatus(), timeMs, memoryKb);
                }
                boolean ok = normalize(stdout).equals(normalize(expected));
                yield new CaseResult(ok ? JudgeStatus.AC : JudgeStatus.WA, timeMs, memoryKb,
                    ok ? null : "第 " + caseNo + " 个测试点答案错误",
                    ok ? null : truncateCaseText(input), ok ? null : truncateCaseText(stdout),
                    ok ? null : truncateCaseText(expected));
            }
            case "Time Limit Exceeded" ->
                new CaseResult(JudgeStatus.TLE, timeMs, memoryKb, "第 " + caseNo + " 个测试点运行超时");
            case "Memory Limit Exceeded" ->
                new CaseResult(JudgeStatus.MLE, timeMs, memoryKb, "第 " + caseNo + " 个测试点内存超限");
            case "Output Limit Exceeded" ->
                outputLimitExceeded(caseNo, timeMs, memoryKb);
            case "Nonzero Exit Status", "Signalled", "Dangerous Syscall" ->
                runtimeError(caseNo, result.exitStatus(), timeMs, memoryKb);
            default -> {
                log.error("go-judge 返回未知状态：{} case={}", status, caseNo);
                yield new CaseResult(JudgeStatus.SE, timeMs, memoryKb, "判题服务返回异常");
            }
        };
    }

    private static CaseResult outputLimitExceeded(int caseNo, int timeMs, int memoryKb) {
        return new CaseResult(JudgeStatus.OLE, timeMs, memoryKb,
            "第 " + caseNo + " 个测试点输出超过限制");
    }

    private static boolean exceedsTimeLimit(GoJudgeClient.Result result, int timeLimitMs) {
        long cpuTime = result.time() == null ? 0 : result.time();
        long runTime = result.runTime() == null ? 0 : result.runTime();
        return Math.max(cpuTime, runTime) > Math.max(1, timeLimitMs) * 1_000_000L;
    }

    private static boolean exceedsMemoryLimit(GoJudgeClient.Result result, int memoryLimitMb) {
        long memory = result.memory() == null ? 0 : result.memory();
        return memory > Math.max(1, memoryLimitMb) * 1024L * 1024L;
    }

    /** 换行统一为 \n；去掉每行行尾空格和文件末尾空行。 */
    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String[] lines = value.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        int end = lines.length;
        while (end > 0 && lines[end - 1].stripTrailing().isEmpty()) {
            end--;
        }
        StringBuilder normalized = new StringBuilder();
        for (int i = 0; i < end; i++) {
            if (i > 0) {
                normalized.append('\n');
            }
            normalized.append(lines[i].stripTrailing());
        }
        return normalized.toString();
    }

    // 隐藏用例的输入可能被打到 stderr，运行错误不把 stderr 返回给学生。
    private CaseResult runtimeError(int caseNo, Integer exitStatus, int timeMs, int memoryKb) {
        String suffix = exitStatus == null ? "" : "（退出状态 " + exitStatus + "）";
        return new CaseResult(JudgeStatus.RE, timeMs, memoryKb,
            "第 " + caseNo + " 个测试点运行错误" + suffix);
    }

    private static String output(java.util.Map<String, String> files, String name) {
        if (files == null) {
            return "";
        }
        return files.getOrDefault(name, "");
    }

    private static int toInt(long value) {
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, value));
    }

    private static String truncate(String value) {
        int limit = MAX_MESSAGE;
        if (value.length() <= limit) {
            return value;
        }
        return value.substring(0, limit) + "\n...(已截断)";
    }

    /** 仅用于结果页展示；保留空白字符，方便定位输出格式差异。 */
    static String truncateCaseText(String value) {
        if (value == null || value.length() <= MAX_CASE_TEXT_LENGTH) {
            return value;
        }
        int end = MAX_CASE_TEXT_LENGTH;
        if (Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end) + OUTPUT_TRUNCATED;
    }

    public record CaseResult(JudgeStatus status, int timeMs, int memoryKb, String message,
                             String input, String actualOutput, String expectedOutput) {

        public CaseResult(JudgeStatus status, int timeMs, int memoryKb, String message) {
            this(status, timeMs, memoryKb, message, null, null, null);
        }
    }
}
