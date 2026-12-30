package com.codeleap.diagnosis;

import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "ai.diagnosis.worker-enabled", havingValue = "true", matchIfMissing = true)
public class AiDiagnosisScheduler {
    private static final Logger log = LoggerFactory.getLogger(AiDiagnosisScheduler.class);
    private final AiDiagnosisTaskMapper taskMapper;
    private final AiDiagnosisDispatcher dispatcher;
    private final AiDiagnosisProperties properties;

    public AiDiagnosisScheduler(AiDiagnosisTaskMapper taskMapper, AiDiagnosisDispatcher dispatcher,
                                AiDiagnosisProperties properties) {
        this.taskMapper = taskMapper;
        this.dispatcher = dispatcher;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${ai.diagnosis.poll-interval-ms:1000}")
    public void dispatchDue() {
        try {
            LocalDateTime now = LocalDateTime.now();
            taskMapper.recoverExpired(now);
            taskMapper.failExpiredAtLimit(now);
            List<AiDiagnosisTask> tasks = taskMapper.findDue(now,
                Math.min(200, Math.max(1, properties.getPollBatchSize())));
            for (AiDiagnosisTask task : tasks) {
                dispatcher.wake(task.getId());
            }
        } catch (Exception e) {
            log.warn("Unable to dispatch due AI diagnosis tasks: {}", e.getClass().getSimpleName());
        }
    }
}
