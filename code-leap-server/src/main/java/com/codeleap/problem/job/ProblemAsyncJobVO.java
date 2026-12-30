package com.codeleap.problem.job;

import java.time.LocalDateTime;

public record ProblemAsyncJobVO(
    String jobId,
    String type,
    String status,
    int totalCount,
    int successCount,
    int skippedCount,
    int failedCount,
    int progressPercent,
    String errorCode,
    String errorMessage,
    boolean reportAvailable,
    boolean retryable,
    LocalDateTime createTime,
    LocalDateTime startedTime,
    LocalDateTime finishedTime
) {
    public static ProblemAsyncJobVO from(ProblemAsyncJobRepository.JobRecord job) {
        int processed = job.successCount() + job.skippedCount() + job.failedCount();
        int progress = job.totalCount() <= 0 ? (job.terminal() ? 100 : 0)
            : Math.min(100, (int) Math.round(processed * 100.0 / job.totalCount()));
        return new ProblemAsyncJobVO(job.jobId(), job.type(), job.status(), job.totalCount(),
            job.successCount(), job.skippedCount(), job.failedCount(), progress, job.errorCode(),
            job.errorMessage(), job.resultObjectKey() != null,
            ProblemAsyncJobRepository.PUBLISH.equals(job.type())
                && ProblemAsyncJobRepository.FAILED.equals(job.status()),
            job.createTime(), job.startedTime(), job.finishedTime());
    }
}
