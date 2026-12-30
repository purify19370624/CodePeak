package com.codeleap.diagnosis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import com.codeleap.common.BizException;
import com.codeleap.judge.JudgeSubmission;
import com.codeleap.judge.JudgeSubmissionMapper;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class AiDiagnosisQueryServiceTests {
    @Test
    void exposesRetryAndTerminalFailureStatesWithoutInternalData() {
        JudgeSubmissionMapper submissions = mock(JudgeSubmissionMapper.class);
        AiDiagnosisTaskMapper tasks = mock(AiDiagnosisTaskMapper.class);
        when(submissions.selectOneById(11L)).thenReturn(submission());
        AiDiagnosisTask task = new AiDiagnosisTask();
        task.setSubmissionId(11L);
        task.setStatus("RETRY_WAIT");
        task.setAttemptCount(1);
        task.setMaxAttempts(3);
        when(tasks.findBySubmissionId(11L)).thenReturn(task);
        AiDiagnosisQueryService service = new AiDiagnosisQueryService(submissions, tasks,
            mock(AiDiagnosisResultMapper.class), new ObjectMapper(), new AiDiagnosisProperties());

        AiDiagnosisVO retrying = service.get(1L, 11L);
        assertTrue(retrying.retrying());
        assertFalse(retrying.canRetry());

        task.setStatus("FAILED");
        task.setErrorMessage("Temporary failure");
        AiDiagnosisVO failed = service.get(1L, 11L);
        assertFalse(failed.retrying());
        assertTrue(failed.canRetry());
        assertEquals("Temporary failure", failed.message());
    }

    @Test
    void doesNotExposeAnotherUsersSubmission() {
        JudgeSubmissionMapper submissions = mock(JudgeSubmissionMapper.class);
        when(submissions.selectOneById(11L)).thenReturn(submission());
        AiDiagnosisQueryService service = new AiDiagnosisQueryService(submissions,
            mock(AiDiagnosisTaskMapper.class), mock(AiDiagnosisResultMapper.class),
            new ObjectMapper(), new AiDiagnosisProperties());
        assertThrows(BizException.class, () -> service.get(2L, 11L));
    }

    @Test
    void restoresCompletedDiagnosisFromPersistentResultWhenTaskSnapshotIsEmpty() throws Exception {
        JudgeSubmissionMapper submissions = mock(JudgeSubmissionMapper.class);
        AiDiagnosisTaskMapper tasks = mock(AiDiagnosisTaskMapper.class);
        AiDiagnosisResultMapper results = mock(AiDiagnosisResultMapper.class);
        when(submissions.selectOneById(11L)).thenReturn(submission());
        AiDiagnosisTask task = new AiDiagnosisTask();
        task.setSubmissionId(11L);
        task.setStatus("COMPLETED");
        task.setPromptVersion("diagnosis-v3-function-only");
        when(tasks.findBySubmissionId(11L)).thenReturn(task);

        AiDiagnosisProperties properties = new AiDiagnosisProperties();
        AiDiagnosisResult expected = new AiDiagnosisResult(AiDiagnosisCategory.LOGIC_ERROR,
            "已保存的诊断结论", "循环边界错误", AiDiagnosisEvidenceSufficiency.SUFFICIENT,
            List.of(), List.of("检查循环条件"), null);
        AiDiagnosisResultRecord stored = new AiDiagnosisResultRecord();
        stored.setResultJson(new ObjectMapper().writeValueAsString(expected));
        stored.setPromptVersion(properties.getPromptVersion());
        when(results.findBySubmissionAndUser(11L, 1L)).thenReturn(stored);

        AiDiagnosisVO restored = new AiDiagnosisQueryService(submissions, tasks, results,
            new ObjectMapper(), properties).get(1L, 11L);

        assertEquals("COMPLETED", restored.status());
        assertNotNull(restored.result());
        assertEquals("已保存的诊断结论", restored.result().summary());
        assertFalse(restored.outdated());
    }

    private static JudgeSubmission submission() {
        JudgeSubmission submission = new JudgeSubmission();
        submission.setId(11L);
        submission.setUserId(1L);
        submission.setCreateTime(LocalDateTime.now());
        return submission;
    }
}
