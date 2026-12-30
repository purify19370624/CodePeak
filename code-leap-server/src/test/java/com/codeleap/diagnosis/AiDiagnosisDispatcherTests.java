package com.codeleap.diagnosis;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

class AiDiagnosisDispatcherTests {
    @Test
    void coalescesSchedulerWakesUntilTheCurrentAttemptFinishes() {
        AiDiagnosisAsyncRunner runner = mock(AiDiagnosisAsyncRunner.class);
        CompletableFuture<Void> attempt = new CompletableFuture<>();
        when(runner.run(9L)).thenReturn(attempt);
        AiDiagnosisProperties properties = new AiDiagnosisProperties();
        AiDiagnosisDispatcher dispatcher = new AiDiagnosisDispatcher(runner, properties);

        dispatcher.wake(9L);
        dispatcher.wake(9L);
        dispatcher.wake(9L);
        verify(runner, times(1)).run(9L);

        attempt.complete(null);
        dispatcher.wake(9L);
        verify(runner, times(2)).run(9L);
    }
}
