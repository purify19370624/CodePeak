package com.codeleap.diagnosis;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.codeleap.judge.JudgeSubmission;
import com.codeleap.judge.JudgeSubmissionMapper;
import com.codeleap.judge.JudgeCaseResultMapper;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.version.ProblemVersion;
import com.codeleap.problem.version.ProblemVersionMapper;

import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** Reads only public problem projections. Hidden test rows are never queried here. */
@Component
public class AiDiagnosisContextBuilder {
    private static final int MAX_CODE_LINES = 600;
    private static final Pattern COMPILER_LINE = Pattern.compile(
        "(?:main\\.(?:cpp|c|java|py|js):|^|\\s)(\\d+)(?::\\d+)?:\\s*(?:fatal )?error", Pattern.CASE_INSENSITIVE);

    private final JudgeSubmissionMapper submissionMapper;
    private final ProblemVersionMapper versionMapper;
    private final ProblemMapper problemMapper;
    private final AiDiagnosisPublicDataMapper publicDataMapper;
    private final JudgeCaseResultMapper caseResultMapper;
    private final ObjectMapper objectMapper;

    public AiDiagnosisContextBuilder(JudgeSubmissionMapper submissionMapper,
                                     ProblemVersionMapper versionMapper,
                                     ProblemMapper problemMapper,
                                     AiDiagnosisPublicDataMapper publicDataMapper,
                                     JudgeCaseResultMapper caseResultMapper,
                                     ObjectMapper objectMapper) {
        this.submissionMapper = submissionMapper;
        this.versionMapper = versionMapper;
        this.problemMapper = problemMapper;
        this.publicDataMapper = publicDataMapper;
        this.caseResultMapper = caseResultMapper;
        this.objectMapper = objectMapper;
    }

    public String snapshot(Long submissionId) {
        JudgeSubmission submission = submissionMapper.selectOneById(submissionId);
        if (submission == null) {
            throw new IllegalStateException("submission missing");
        }
        String title;
        String description;
        String inputDesc;
        String outputDesc;
        String sampleInput;
        String sampleOutput;
        int timeLimitMs;
        int memoryLimitMb;
        List<String> tags;
        if (submission.getProblemVersionId() != null) {
            ProblemVersion version = versionMapper.selectOneById(submission.getProblemVersionId());
            if (version == null) {
                throw new IllegalStateException("problem version missing");
            }
            title = version.getTitle();
            description = version.getDescription();
            inputDesc = version.getInputDesc();
            outputDesc = version.getOutputDesc();
            sampleInput = version.getSampleInput();
            sampleOutput = version.getSampleOutput();
            timeLimitMs = positive(version.getTimeLimitMs(), 1000);
            memoryLimitMb = positive(version.getMemoryLimitMb(), 256);
            tags = publicDataMapper.versionTags(version.getId());
        } else {
            Problem problem = problemMapper.selectOneById(submission.getProblemId());
            if (problem == null) {
                throw new IllegalStateException("problem missing");
            }
            title = problem.getTitle();
            description = problem.getDescription();
            inputDesc = problem.getInputDesc();
            outputDesc = problem.getOutputDesc();
            sampleInput = problem.getSampleInput();
            sampleOutput = problem.getSampleOutput();
            timeLimitMs = positive(problem.getTimeLimitMs(), 1000);
            memoryLimitMb = positive(problem.getMemoryLimitMb(), 256);
            tags = publicDataMapper.problemTags(problem.getId());
        }
        AiDiagnosisContext context = new AiDiagnosisContext(
            clip(title, 1000), clip(description, 12000), clip(inputDesc, 8000),
            clip(outputDesc, 8000), clip(sampleInput, 8000), clip(sampleOutput, 8000),
            tags == null ? List.of() : tags.stream().filter(value -> value != null && !value.isBlank()).limit(30).toList(),
            submission.getLanguage(), submission.getStatus(), value(submission.getTimeUsedMs()),
            value(submission.getMemoryUsedKb()), timeLimitMs, memoryLimitMb,
            safeError(submission), safeCases(submission.getId()), numberedCode(submission));
        return objectMapper.writeValueAsString(context);
    }

    public AiDiagnosisContext parse(String snapshot) {
        return objectMapper.readValue(snapshot, AiDiagnosisContext.class);
    }

    private static List<AiDiagnosisContext.NumberedCode> numberedCode(JudgeSubmission submission) {
        String normalized = submission.getCode() == null ? "" : submission.getCode().replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        if (lines.length <= MAX_CODE_LINES) {
            return List.of(new AiDiagnosisContext.NumberedCode(1, normalized, List.of()));
        }
        int center = "CE".equals(submission.getStatus())
            ? compilerLine(submission.getErrorMessage(), lines.length) : 1;
        int start = Math.max(0, Math.min(lines.length - MAX_CODE_LINES,
            center <= 150 ? 0 : center - 150));
        int end = Math.min(lines.length, start + MAX_CODE_LINES);
        String excerpt = String.join("\n", java.util.Arrays.copyOfRange(lines, start, end));
        List<Integer> omitted = new ArrayList<>();
        if (start > 0) omitted.add(1);
        if (start > 0) omitted.add(start);
        if (end < lines.length) omitted.add(end + 1);
        if (end < lines.length) omitted.add(lines.length);
        return List.of(new AiDiagnosisContext.NumberedCode(start + 1, excerpt, omitted));
    }

    private List<AiDiagnosisContext.CaseSummary> safeCases(Long submissionId) {
        List<com.codeleap.judge.JudgeCaseResult> rows = caseResultMapper.findSafeSummaries(submissionId);
        if (rows == null) return List.of();
        return rows.stream().limit(200).map(row -> new AiDiagnosisContext.CaseSummary(
            row.getCaseNo(), row.getStatus(), Math.max(0, value(row.getTimeUsedMs())),
            Math.max(0, value(row.getMemoryUsedKb())))).toList();
    }

    private static int compilerLine(String message, int lineCount) {
        if (message == null) return 1;
        Matcher matcher = COMPILER_LINE.matcher(message);
        if (!matcher.find()) return 1;
        try {
            return Math.max(1, Math.min(lineCount, Integer.parseInt(matcher.group(1))));
        } catch (NumberFormatException ignored) {
            return 1;
        }
    }

    private static String safeError(JudgeSubmission submission) {
        if ("CE".equals(submission.getStatus())) {
            return "编译器诊断（编译阶段不读取测试数据）：\n" + clip(submission.getErrorMessage(), 12000);
        }
        if ("RE".equals(submission.getStatus())) {
            String message = submission.getErrorMessage();
            if (message != null) {
                Matcher exit = Pattern.compile("(?:退出状态|exit status|signal)\\s*[:：]?\\s*(-?\\d+)",
                    Pattern.CASE_INSENSITIVE).matcher(message);
                if (exit.find()) {
                    return "程序异常终止，归一化退出状态：" + exit.group(1) + "；未提供原始标准错误。";
                }
            }
            return "程序异常终止；未提供原始标准错误或测试数据。";
        }
        if ("TLE".equals(submission.getStatus())) {
            return "程序运行超过时间限制；未提供隐藏测试输入、输出或失败用例内容。";
        }
        if ("MLE".equals(submission.getStatus())) {
            return "程序运行超过内存限制；未提供隐藏测试输入、输出或失败用例内容。";
        }
        if ("OLE".equals(submission.getStatus())) {
            return "程序输出超过限制；未提供隐藏测试输入、期望输出或实际输出。";
        }
        return "程序输出与期望结果不一致；未提供隐藏测试输入、期望输出或实际输出。";
    }

    private static int positive(Integer value, int fallback) {
        return value == null || value <= 0 ? fallback : value;
    }

    private static int value(Integer value) {
        return value == null ? 0 : Math.max(0, value);
    }

    private static String clip(String value, int max) {
        if (value == null) return "";
        if (value.length() <= max) return value;
        return value.substring(0, max) + "\n...[内容因上下文长度限制已截断]";
    }
}
