package com.codeleap.problem.job;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

import com.codeleap.common.BizException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ProblemImportJobProcessor {

    private static final Logger log = LoggerFactory.getLogger(ProblemImportJobProcessor.class);

    private final ProblemAsyncJobRepository repository;
    private final ProblemJobObjectStore objectStore;
    private final ProblemJobStateService stateService;
    private final ProblemImportPersistenceService persistenceService;
    private final ProblemJobProperties properties;

    public ProblemImportJobProcessor(ProblemAsyncJobRepository repository,
                                     ProblemJobObjectStore objectStore,
                                     ProblemJobStateService stateService,
                                     ProblemImportPersistenceService persistenceService,
                                     ProblemJobProperties properties) {
        this.repository = repository;
        this.objectStore = objectStore;
        this.stateService = stateService;
        this.persistenceService = persistenceService;
        this.properties = properties;
    }

    public void process(String jobId) {
        var job = repository.findJob(jobId).orElse(null);
        if (job == null || job.terminal()) return;
        if (repository.isCancelRequested(jobId)) {
            repository.finishCanceledJob(jobId, LocalDateTime.now());
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        String owner = owner();
        if (!repository.claimJob(jobId, owner, now, now.plus(properties.getLeaseDuration()))) return;
        job = repository.findJob(jobId).orElseThrow();
        try {
            byte[] content = objectStore.get(job.objectKey());
            int imported = persistenceService.importAndComplete(jobId, job.fileName(), content);
            if (imported < 0) {
                return;
            }
            log.info("Problem import job completed: jobId={}, imported={}", jobId,
                repository.findJob(jobId).map(ProblemAsyncJobRepository.JobRecord::successCount).orElse(0));
        } catch (BizException e) {
            if (repository.isCancelRequested(jobId)) {
                repository.finishCanceledJob(jobId, LocalDateTime.now());
                return;
            }
            String reportKey = "problem-jobs/reports/" + jobId + ".txt";
            objectStore.put(reportKey, ("导入失败：" + e.getMessage() + "\r\n").getBytes(StandardCharsets.UTF_8),
                "text/plain; charset=utf-8");
            repository.failImport(jobId, "IMPORT_INVALID", e.getMessage(), reportKey, LocalDateTime.now());
        } catch (Exception e) {
            log.warn("Problem import job attempt failed: jobId={}, attempt={}", jobId, job.attemptCount(), e);
            if (repository.isCancelRequested(jobId)) {
                repository.finishCanceledJob(jobId, LocalDateTime.now());
                return;
            }
            if (job.attemptCount() >= job.maxAttempts()) {
                repository.exhaustJob(jobId, "IMPORT_UNAVAILABLE", safeMessage(e), LocalDateTime.now());
            } else {
                stateService.retryImport(jobId, "IMPORT_RETRY", safeMessage(e));
            }
        }
    }

    private static String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }

    private static String owner() {
        return "worker-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
