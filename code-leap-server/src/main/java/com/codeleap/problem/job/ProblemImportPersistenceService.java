package com.codeleap.problem.job;

import java.time.LocalDateTime;

import com.codeleap.problem.service.ProblemExcelImportService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 题目写入与任务成功状态处于同一个事务，崩溃重投不会形成半个导入任务。 */
@Service
public class ProblemImportPersistenceService {

    private final ProblemExcelImportService importService;
    private final ProblemAsyncJobRepository repository;

    public ProblemImportPersistenceService(ProblemExcelImportService importService,
                                           ProblemAsyncJobRepository repository) {
        this.importService = importService;
        this.repository = repository;
    }

    @Transactional
    public int importAndComplete(String jobId, String fileName, byte[] content) {
        var job = repository.findJobForUpdate(jobId).orElseThrow();
        if (ProblemAsyncJobRepository.CANCEL_REQUESTED.equals(job.status())) {
            repository.finishCanceledJob(jobId, LocalDateTime.now());
            return -1;
        }
        if (!ProblemAsyncJobRepository.RUNNING.equals(job.status())) {
            return -1;
        }
        var result = importService.importProblems(fileName, content);
        repository.completeImport(jobId, result.importedCount(), LocalDateTime.now());
        return result.importedCount();
    }
}
