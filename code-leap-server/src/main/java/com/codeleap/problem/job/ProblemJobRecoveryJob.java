package com.codeleap.problem.job;

import java.time.LocalDateTime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Rabbit 消息可能因进程退出或死信而缺失；任务事实仍在数据库，扫描器重新生成通知。 */
@Component
@ConditionalOnProperty(prefix = "problem.jobs", name = "outbox-enabled", havingValue = "true",
    matchIfMissing = true)
public class ProblemJobRecoveryJob {

    private final ProblemAsyncJobRepository repository;

    public ProblemJobRecoveryJob(ProblemAsyncJobRepository repository) {
        this.repository = repository;
    }

    @Scheduled(fixedDelay = 30000, initialDelay = 0)
    public void recover() {
        LocalDateTime now = LocalDateTime.now();
        repository.cancelExpiredImportRequests(now);
        for (String work : repository.recoverStaleWork(now, now.minusMinutes(2))) {
            if (work.contains("|")) {
                String[] parts = work.split("\\|", 2);
                repository.insertOutbox(parts[0], ProblemJobProperties.PUBLISH_ROUTING, work, now);
            } else {
                repository.insertOutbox(work, ProblemJobProperties.IMPORT_ROUTING, work, now);
            }
        }
    }
}
