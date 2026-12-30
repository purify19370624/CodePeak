package com.codeleap.problem.job;

import java.time.LocalDateTime;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 在一个短事务中推进明细并重新聚合任务计数，避免最后一次完成被并发覆盖。 */
@Service
public class ProblemJobStateService {

    private final ProblemAsyncJobRepository repository;
    private final ProblemJobProperties properties;

    public ProblemJobStateService(ProblemAsyncJobRepository repository, ProblemJobProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    @Transactional
    public void finishPublishItem(String jobId, String itemId, String status,
                                  String code, String message) {
        LocalDateTime now = LocalDateTime.now();
        repository.finishItem(itemId, status, code, message, now);
        aggregate(jobId, now);
    }

    @Transactional
    public void retryPublishItem(String jobId, String itemId, String code, String message) {
        LocalDateTime now = LocalDateTime.now();
        repository.rescheduleItem(itemId, code, message);
        repository.insertOutbox(jobId, ProblemJobProperties.PUBLISH_ROUTING,
            jobId + "|" + itemId, now.plus(properties.getRetryDelay()));
        aggregate(jobId, now);
    }

    @Transactional
    public void retryImport(String jobId, String code, String message) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime next = now.plus(properties.getRetryDelay());
        repository.rescheduleJob(jobId, code, message, next);
        repository.insertOutbox(jobId, ProblemJobProperties.IMPORT_ROUTING, jobId, next);
    }

    private void aggregate(String jobId, LocalDateTime now) {
        Map<String, Integer> counts = repository.itemStatusCounts(jobId);
        int published = counts.getOrDefault(ProblemAsyncJobRepository.PUBLISHED, 0);
        int skipped = counts.getOrDefault(ProblemAsyncJobRepository.SKIPPED, 0);
        int failed = counts.getOrDefault(ProblemAsyncJobRepository.VALIDATION_FAILED, 0)
            + counts.getOrDefault(ProblemAsyncJobRepository.CONFLICT, 0)
            + counts.getOrDefault(ProblemAsyncJobRepository.FAILED, 0)
            + counts.getOrDefault(ProblemAsyncJobRepository.CANCELED, 0);
        if (repository.hasActiveItems(jobId)) {
            repository.updatePublishProgress(jobId, published, skipped, failed, now);
            return;
        }
        var job = repository.findJob(jobId).orElseThrow();
        String status;
        if (ProblemAsyncJobRepository.CANCEL_REQUESTED.equals(job.status())
            || ProblemAsyncJobRepository.CANCELED.equals(job.status())) {
            status = ProblemAsyncJobRepository.CANCELED;
        } else if (failed == 0) {
            status = ProblemAsyncJobRepository.SUCCEEDED;
        } else if (published + skipped > 0) {
            status = ProblemAsyncJobRepository.PARTIAL_SUCCEEDED;
        } else {
            status = ProblemAsyncJobRepository.FAILED;
        }
        repository.finishPublishAggregate(jobId, status, published, skipped, failed, now);
    }
}
