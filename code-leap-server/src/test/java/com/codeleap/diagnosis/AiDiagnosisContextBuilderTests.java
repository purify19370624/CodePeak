package com.codeleap.diagnosis;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import com.codeleap.judge.JudgeSubmission;
import com.codeleap.judge.JudgeSubmissionMapper;
import com.codeleap.judge.JudgeCaseResultMapper;
import com.codeleap.judge.JudgeCaseResult;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.version.ProblemVersion;
import com.codeleap.problem.version.ProblemVersionMapper;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class AiDiagnosisContextBuilderTests {
    @Test
    void snapshotContainsOnlyPublicProblemDataAndNormalizedRuntimeError() {
        JudgeSubmissionMapper submissions = mock(JudgeSubmissionMapper.class);
        ProblemVersionMapper versions = mock(ProblemVersionMapper.class);
        AiDiagnosisPublicDataMapper publicData = mock(AiDiagnosisPublicDataMapper.class);
        JudgeCaseResultMapper cases = mock(JudgeCaseResultMapper.class);
        JudgeSubmission submission = new JudgeSubmission();
        submission.setId(7L);
        submission.setProblemId(3L);
        submission.setProblemVersionId(9L);
        submission.setUserId(1L);
        submission.setLanguage("cpp");
        submission.setStatus("RE");
        submission.setCode("int main() {\n  return 2;\n}");
        submission.setErrorMessage("程序运行错误（退出状态 2）；HIDDEN_STDERR_SENTINEL");
        ProblemVersion version = new ProblemVersion();
        version.setId(9L);
        version.setTitle("Public title");
        version.setDescription("Public statement");
        version.setSampleInput("1 2");
        version.setSampleOutput("3");
        version.setTimeLimitMs(1000);
        version.setMemoryLimitMb(256);
        when(submissions.selectOneById(7L)).thenReturn(submission);
        when(versions.selectOneById(9L)).thenReturn(version);
        when(publicData.versionTags(9L)).thenReturn(List.of("simulation"));
        JudgeCaseResult failedCase = new JudgeCaseResult();
        failedCase.setCaseNo(2);
        failedCase.setStatus("WA");
        failedCase.setTimeUsedMs(18);
        failedCase.setMemoryUsedKb(2048);
        failedCase.setMessage("HIDDEN_CASE_MESSAGE");
        when(cases.findSafeSummaries(7L)).thenReturn(List.of(failedCase));

        AiDiagnosisContextBuilder builder = new AiDiagnosisContextBuilder(submissions, versions,
            mock(ProblemMapper.class), publicData, cases, new ObjectMapper());
        String snapshot = builder.snapshot(7L);

        assertTrue(snapshot.contains("Public statement"));
        assertTrue(snapshot.contains("1 2"));
        assertTrue(snapshot.contains("simulation"));
        assertTrue(snapshot.contains("归一化退出状态：2"));
        assertTrue(snapshot.contains("\"caseNo\":2"));
        assertTrue(snapshot.contains("\"timeUsedMs\":18"));
        assertFalse(snapshot.contains("HIDDEN_STDERR_SENTINEL"));
        assertFalse(snapshot.contains("HIDDEN_CASE_MESSAGE"));
        assertFalse(snapshot.contains("expectedHidden"));
        assertFalse(snapshot.contains("actualHidden"));
    }
}
