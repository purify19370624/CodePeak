package com.codeleap.diagnosis;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class AiDiagnosisDispatcher {
    private static final Logger log = LoggerFactory.getLogger(AiDiagnosisDispatcher.class);
    private final AiDiagnosisAsyncRunner runner;
    private final AiDiagnosisProperties properties;
    private final ConcurrentHashMap.KeySetView<Long, Boolean> pendingNotifications =
        ConcurrentHashMap.newKeySet();

    public AiDiagnosisDispatcher(AiDiagnosisAsyncRunner runner, AiDiagnosisProperties properties) {
        this.runner = runner;
        this.properties = properties;
    }

    public void wake(Long taskId) {
        if (!properties.isWorkerEnabled() || taskId == null || !pendingNotifications.add(taskId)) {
            return;
        }
        try {
            CompletableFuture<Void> future = runner.run(taskId);
            future.whenComplete((ignored, error) -> pendingNotifications.remove(taskId));
        } catch (RuntimeException e) {
            pendingNotifications.remove(taskId);
            log.warn("AI diagnosis executor rejected task {}; MySQL scheduler will retry", taskId);
        }
    }
}
