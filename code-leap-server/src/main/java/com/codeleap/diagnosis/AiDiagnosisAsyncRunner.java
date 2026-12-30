package com.codeleap.diagnosis;

import java.util.concurrent.CompletableFuture;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
public class AiDiagnosisAsyncRunner {
    private final AiDiagnosisWorker worker;

    public AiDiagnosisAsyncRunner(AiDiagnosisWorker worker) {
        this.worker = worker;
    }

    @Async("aiDiagnosisExecutor")
    public CompletableFuture<Void> run(Long taskId) {
        try {
            worker.process(taskId);
            return CompletableFuture.completedFuture(null);
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(e);
        }
    }
}
