package com.codeleap.problem.job;

import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 将数据库 Outbox 可靠地发布到 RabbitMQ；发送失败只退避记录，不丢任务。 */
@Component
@ConditionalOnProperty(prefix = "problem.jobs", name = "outbox-enabled", havingValue = "true",
    matchIfMissing = true)
public class ProblemJobOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(ProblemJobOutboxRelay.class);

    private final ProblemAsyncJobRepository repository;
    private final ProblemJobRabbitBroker broker;

    public ProblemJobOutboxRelay(ProblemAsyncJobRepository repository, ProblemJobRabbitBroker broker) {
        this.repository = repository;
        this.broker = broker;
    }

    @Scheduled(fixedDelayString = "${problem.jobs.outbox-poll-interval-ms:1000}")
    public void dispatchDue() {
        LocalDateTime now = LocalDateTime.now();
        for (ProblemAsyncJobRepository.OutboxRecord event : repository.claimDueOutbox(now, 20)) {
            try {
                broker.publish(event.routingKey(), event.payload(), event.eventId(), event.jobId());
                repository.markOutboxSent(event.eventId());
            } catch (Exception e) {
                LocalDateTime next = LocalDateTime.now().plusSeconds(
                    Math.min(60, 2L << Math.min(event.attempts(), 5)));
                repository.markOutboxRetry(event.eventId(), e.getMessage(), next);
                log.warn("Problem job outbox delivery failed, event={}, retryAt={}: {}",
                    event.eventId(), next, e.getMessage());
            }
        }
    }
}
