package com.codeleap.diagnosis;

import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** MySQL 保存任务事实，RabbitMQ 负责低延迟通知；发送失败由 Outbox 补偿。 */
@Component
@ConditionalOnProperty(prefix = "ai.diagnosis", name = "rabbit-enabled", havingValue = "true",
    matchIfMissing = true)
public class AiDiagnosisOutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(AiDiagnosisOutboxRelay.class);
    private final AiDiagnosisOutboxMapper mapper;
    private final AiDiagnosisRabbitBroker broker;

    public AiDiagnosisOutboxRelay(AiDiagnosisOutboxMapper mapper, AiDiagnosisRabbitBroker broker) {
        this.mapper = mapper;
        this.broker = broker;
    }

    @Scheduled(fixedDelayString = "${ai.diagnosis.outbox-poll-interval-ms:1000}")
    public void dispatchDue() {
        LocalDateTime now = LocalDateTime.now();
        for (AiDiagnosisOutbox event : mapper.findDue(now, 20)) {
            try {
                broker.publish(event);
                mapper.markSent(event.getId(), LocalDateTime.now());
            } catch (Exception e) {
                int retry = Math.min(60, 2 << Math.min(5, event.getAttemptCount() == null ? 0 : event.getAttemptCount()));
                LocalDateTime next = LocalDateTime.now().plusSeconds(retry);
                mapper.markRetry(event.getId(), truncate(e.getClass().getSimpleName()), next, LocalDateTime.now());
                log.warn("AI diagnosis outbox delivery failed: event={}, retryAt={}", event.getEventId(), next);
            }
        }
    }

    private static String truncate(String value) {
        return value.length() <= 200 ? value : value.substring(0, 200);
    }
}
