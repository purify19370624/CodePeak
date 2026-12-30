package com.codeleap.diagnosis;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

class AiDiagnosisWorkerTests {
    @Test
    void schedulesFiniteRetryForTransientModelFailure() {
        AiDiagnosisTaskMapper mapper = mock(AiDiagnosisTaskMapper.class);
        AiDiagnosisContextBuilder builder = mock(AiDiagnosisContextBuilder.class);
        AiDiagnosisModelClient client = mock(AiDiagnosisModelClient.class);
        AiDiagnosisCompletionService completion = mock(AiDiagnosisCompletionService.class);
        AiDiagnosisProperties properties = new AiDiagnosisProperties();
        properties.setRetryBaseSeconds(30);
        AiDiagnosisTask task = task(1);
        when(mapper.claim(eq(5L), any(), any(), any())).thenReturn(1);
        when(mapper.selectOneById(5L)).thenReturn(task);
        when(builder.parse("snapshot")).thenReturn(new AiDiagnosisContext(
            "title", "desc", "in", "out", "1", "1", List.of(), "cpp", "WA", 0, 0,
            1000, 256, "mismatch", List.of(),
            List.of(new AiDiagnosisContext.NumberedCode(1, "code", List.of()))));
        when(client.diagnose(any())).thenThrow(
            new AiDiagnosisException("MODEL_TRANSPORT", true, "temporary"));

        new AiDiagnosisWorker(mapper, builder, client, completion, properties, new ObjectMapper()).process(5L);

        ArgumentCaptor<LocalDateTime> retryAt = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(mapper).fail(eq(5L), any(), eq(1), eq("MODEL_TRANSPORT"), any(), retryAt.capture(), any());
        org.junit.jupiter.api.Assertions.assertTrue(retryAt.getValue().isAfter(LocalDateTime.now()));
    }

    @Test
    void doesNotRetryPermanentAuthenticationFailure() {
        AiDiagnosisTaskMapper mapper = mock(AiDiagnosisTaskMapper.class);
        AiDiagnosisContextBuilder builder = mock(AiDiagnosisContextBuilder.class);
        AiDiagnosisModelClient client = mock(AiDiagnosisModelClient.class);
        AiDiagnosisCompletionService completion = mock(AiDiagnosisCompletionService.class);
        AiDiagnosisTask task = task(1);
        when(mapper.claim(eq(5L), any(), any(), any())).thenReturn(1);
        when(mapper.selectOneById(5L)).thenReturn(task);
        when(builder.parse("snapshot")).thenReturn(new AiDiagnosisContext(
            "title", "desc", "in", "out", "1", "1", List.of(), "cpp", "CE", 0, 0,
            1000, 256, "compiler", List.of(),
            List.of(new AiDiagnosisContext.NumberedCode(1, "code", List.of()))));
        when(client.diagnose(any())).thenThrow(
            new AiDiagnosisException("AUTHENTICATION", false, "鉴权失败"));

        new AiDiagnosisWorker(mapper, builder, client, completion, new AiDiagnosisProperties(), new ObjectMapper())
            .process(5L);

        verify(mapper).fail(eq(5L), any(), eq(1), eq("AUTHENTICATION"), any(), isNull(), any());
        assertNull(task.getNextRetryAt());
    }

    private static AiDiagnosisTask task(int attempt) {
        AiDiagnosisTask task = new AiDiagnosisTask();
        task.setId(5L);
        task.setSubmissionId(22L);
        task.setStatus("PROCESSING");
        task.setAttemptCount(attempt);
        task.setMaxAttempts(3);
        task.setContextSnapshot("snapshot");
        return task;
    }
}
