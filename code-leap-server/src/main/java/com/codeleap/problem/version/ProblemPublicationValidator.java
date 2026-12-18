package com.codeleap.problem.version;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.codeleap.common.FlexUpdates;
import com.codeleap.judge.JudgeCodePreparer;
import com.codeleap.judge.GoJudgeClient;
import com.codeleap.judge.JudgeLanguage;
import com.codeleap.judge.JudgeResultHandler;
import com.codeleap.judge.JudgeStatus;
import com.mybatisflex.core.query.QueryWrapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** 发布前实际编译并运行五语言参考解，全部通过测试点后才允许发布。 */
@Service
public class ProblemPublicationValidator {

    private final ProblemVersionMapper versionMapper;
    private final ProblemVersionReferenceSolutionMapper solutionMapper;
    private final ProblemVersionTestCaseMapper testCaseMapper;
    private final ProblemVersionValidationMapper validationMapper;
    private final FullTemplateCatalog fullTemplateCatalog;
    private final GoJudgeClient goJudgeClient;
    private final JudgeResultHandler resultHandler;
    private final int caseBatchSize;

    public ProblemPublicationValidator(ProblemVersionMapper versionMapper,
                                       ProblemVersionReferenceSolutionMapper solutionMapper,
                                       ProblemVersionTestCaseMapper testCaseMapper,
                                       ProblemVersionValidationMapper validationMapper,
                                       FullTemplateCatalog fullTemplateCatalog,
                                       GoJudgeClient goJudgeClient,
                                       JudgeResultHandler resultHandler,
                                       @Value("${judge.case-batch-size:8}") int caseBatchSize) {
        this.versionMapper = versionMapper;
        this.solutionMapper = solutionMapper;
        this.testCaseMapper = testCaseMapper;
        this.validationMapper = validationMapper;
        this.fullTemplateCatalog = fullTemplateCatalog;
        this.goJudgeClient = goJudgeClient;
        this.resultHandler = resultHandler;
        this.caseBatchSize = Math.min(Math.max(1, caseBatchSize), 32);
    }

    public boolean validate(Long versionId) {
        ProblemVersion version = versionMapper.selectOneById(versionId);
        if (version == null) {
            return false;
        }
        validationMapper.deleteByQuery(QueryWrapper.create()
            .eq(ProblemVersionValidation::getVersionId, versionId));
        if (!"PROGRAMMING".equals(version.getProblemType())) {
            saveValidation(versionId, "POLICY", "FAILED", 0, 0, 0,
                "当前可信发布仅支持编程题，请先完成该题型的验证规则");
            finish(version, false, "当前可信发布仅支持编程题");
            return false;
        }
        List<ProblemVersionTestCase> cases = testCaseMapper.selectListByQuery(QueryWrapper.create()
            .eq(ProblemVersionTestCase::getVersionId, versionId)
            .orderBy(ProblemVersionTestCase::getCaseNo, true));
        if (cases.isEmpty()) {
            saveValidation(versionId, "POLICY", "FAILED", 0, 0, 0, "题目至少需要一个测试点");
            finish(version, false, "题目至少需要一个测试点");
            return false;
        }
        Map<String, String> solutions = solutionMapper.selectListByQuery(QueryWrapper.create()
                .eq(ProblemVersionReferenceSolution::getVersionId, versionId))
            .stream()
            .collect(Collectors.toMap(ProblemVersionReferenceSolution::getLanguage,
                ProblemVersionReferenceSolution::getCode));
        List<String> failures = new ArrayList<>();
        for (JudgeLanguage language : JudgeLanguage.values()) {
            String code = solutions.get(language.key());
            if (code == null || code.isBlank()) {
                saveValidation(versionId, language.key(), "FAILED", 0, cases.size(), 0,
                    "缺少参考代码");
                failures.add(language.key() + " 缺少参考代码");
                continue;
            }
            ValidationResult result = validateLanguage(language, code,
                fullTemplateCatalog.completeTemplate(version.getProblemId(), language.key()), cases, version);
            saveValidation(versionId, language.key(), result.status(), result.passedCases(),
                cases.size(), result.timeUsedMs(), result.message());
            if (!"PASSED".equals(result.status())) {
                failures.add(language.key() + "：" + result.message());
            }
        }
        boolean passed = failures.isEmpty();
        finish(version, passed, passed ? "五语言参考解均通过全部测试点"
            : "验题未通过：" + String.join("；", failures));
        return passed;
    }

    private ValidationResult validateLanguage(JudgeLanguage language, String code, String completeTemplate,
                                              List<ProblemVersionTestCase> cases, ProblemVersion version) {
        String fileId = null;
        int maxTimeMs = 0;
        try {
            String sourceCode = JudgeCodePreparer.prepare(language, code, completeTemplate);
            GoJudgeClient.Result compile = goJudgeClient.compile(language, sourceCode);
            if (resultHandler.isSandboxError(compile.status())) {
                return new ValidationResult("FAILED", 0, 0, "判题服务不可用");
            }
            if (!"Accepted".equals(compile.status())) {
                return new ValidationResult("FAILED", 0, 0,
                    "编译失败：" + resultHandler.compileError(compile));
            }
            if (language.artifactName() != null) {
                fileId = compile.fileIds() == null ? null : compile.fileIds().get(language.artifactName());
                if (fileId == null) {
                    return new ValidationResult("FAILED", 0, 0, "编译产物缺失");
                }
            }
            int timeLimit = language.effectiveTimeLimitMs(version.getTimeLimitMs());
            int memoryLimit = language.effectiveMemoryLimitMb(version.getMemoryLimitMb());
            int passed = 0;
            for (int start = 0; start < cases.size(); start += caseBatchSize) {
                List<ProblemVersionTestCase> batch = cases.subList(start,
                    Math.min(start + caseBatchSize, cases.size()));
                List<GoJudgeClient.RunSpec> specs = batch.stream()
                    .map(item -> new GoJudgeClient.RunSpec(item.getInput(), item.getOutput()))
                    .toList();
                List<GoJudgeClient.Result> results = goJudgeClient.runBatch(
                    language, fileId, sourceCode, specs, timeLimit, memoryLimit);
                for (int i = 0; i < results.size(); i++) {
                    JudgeResultHandler.CaseResult judged = resultHandler.judgeCase(
                        results.get(i), batch.get(i).getOutput(), start + i + 1, timeLimit, memoryLimit);
                    maxTimeMs = Math.max(maxTimeMs, judged.timeMs());
                    if (judged.status() != JudgeStatus.AC) {
                        return new ValidationResult("FAILED", passed, maxTimeMs,
                            "测试点 #" + (start + i + 1) + " 未通过（" + judged.status().name() + "）");
                    }
                    passed++;
                }
            }
            return new ValidationResult("PASSED", passed, maxTimeMs, "全部测试点通过");
        } catch (Exception e) {
            return new ValidationResult("FAILED", 0, maxTimeMs,
                "验题服务不可用：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        } finally {
            if (fileId != null) {
                try {
                    goJudgeClient.deleteFile(fileId);
                } catch (Exception ignored) {
                    // 清理失败不覆盖已经得到的验题结论。
                }
            }
        }
    }

    private void saveValidation(Long versionId, String language, String status, int passedCases,
                                int totalCases, int timeUsedMs, String message) {
        ProblemVersionValidation row = new ProblemVersionValidation();
        row.setVersionId(versionId);
        row.setLanguage(language);
        row.setStatus(status);
        row.setPassedCases(passedCases);
        row.setTotalCases(totalCases);
        row.setTimeUsedMs(timeUsedMs);
        row.setMessage(message == null ? null : message.length() > 2048 ? message.substring(0, 2048) : message);
        row.setCreateTime(LocalDateTime.now());
        validationMapper.insertSelective(row);
    }

    private void finish(ProblemVersion version, boolean passed, String message) {
        String storedMessage = message == null ? null : message.length() <= 2048 ? message : message.substring(0, 2048);
        ProblemVersion update = FlexUpdates.entity(ProblemVersion.class, changes -> changes
            .set(ProblemVersion::getStatus,
                passed ? ProblemVersion.IN_REVIEW : ProblemVersion.CHANGES_REQUESTED, true)
            .set(ProblemVersion::getValidationStatus,
                passed ? ProblemVersion.VALIDATION_PASSED : ProblemVersion.VALIDATION_FAILED, true)
            .set(ProblemVersion::getValidationMessage, storedMessage, true));
        versionMapper.updateByQuery(update, true, QueryWrapper.create()
            .eq(ProblemVersion::getId, version.getId()));
    }

    private record ValidationResult(String status, int passedCases, int timeUsedMs, String message) {
    }
}
