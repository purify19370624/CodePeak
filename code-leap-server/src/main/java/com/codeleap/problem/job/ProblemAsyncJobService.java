package com.codeleap.problem.job;

import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import com.codeleap.common.BizException;
import com.codeleap.common.PageResult;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.mapper.ProblemMapper;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProblemAsyncJobService {

    private static final int MAX_IMPORT_BYTES = 20 * 1024 * 1024;

    private final ProblemAsyncJobRepository repository;
    private final ProblemJobObjectStore objectStore;
    private final ProblemJobProperties properties;
    private final ProblemMapper problemMapper;
    private final TransactionTemplate transactionTemplate;

    public ProblemAsyncJobService(ProblemAsyncJobRepository repository, ProblemJobObjectStore objectStore,
                                  ProblemJobProperties properties, ProblemMapper problemMapper,
                                  TransactionTemplate transactionTemplate) {
        this.repository = repository;
        this.objectStore = objectStore;
        this.properties = properties;
        this.problemMapper = problemMapper;
        this.transactionTemplate = transactionTemplate;
    }

    public ProblemAsyncJobCreatedVO createImport(long userId, String idempotencyKey, MultipartFile file) {
        validateImport(file);
        String key = normalizeKey(idempotencyKey);
        var existing = repository.findByIdempotency(userId, ProblemAsyncJobRepository.IMPORT, key);
        if (existing.isPresent()) {
            return created(existing.get());
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (java.io.IOException e) {
            throw new BizException("读取导入文件失败");
        }
        String jobId = UUID.randomUUID().toString();
        String objectKey = "problem-jobs/inputs/" + jobId + ".xlsx";
        objectStore.put(objectKey, content, file.getContentType());
        String digest = sha256(content);
        String filename = file.getOriginalFilename();
        try {
            transactionTemplate.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now();
                repository.insertImportJob(jobId, userId, key, filename, objectKey, digest,
                    properties.getMaxAttempts(), now);
                repository.insertOutbox(jobId, ProblemJobProperties.IMPORT_ROUTING, jobId, now);
            });
        } catch (DuplicateKeyException race) {
            return repository.findByIdempotency(userId, ProblemAsyncJobRepository.IMPORT, key)
                .map(this::created)
                .orElseThrow(() -> race);
        }
        return new ProblemAsyncJobCreatedVO(jobId, ProblemAsyncJobRepository.QUEUED);
    }

    public ProblemAsyncJobCreatedVO createPublish(long userId, String idempotencyKey, List<Long> rawIds) {
        List<Long> ids = rawIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
        if (ids.isEmpty()) throw new BizException("请选择要发布的题目");
        if (ids.size() > 50) throw new BizException("一次最多发布 50 道题");
        String key = normalizeKey(idempotencyKey);
        var existing = repository.findByIdempotency(userId, ProblemAsyncJobRepository.PUBLISH, key);
        if (existing.isPresent()) return created(existing.get());
        String jobId = UUID.randomUUID().toString();
        try {
            transactionTemplate.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now();
                repository.insertPublishJob(jobId, userId, key, ids.size(), properties.getMaxAttempts(), now);
                for (Long problemId : ids) {
                    Problem problem = problemMapper.selectOneById(problemId);
                    String itemId = UUID.randomUUID().toString();
                    repository.insertPublishItem(itemId, jobId, problemId,
                        problem == null ? null : problem.getPublishedVersionId(),
                        problem == null ? null : problem.getContentRevision(), now);
                    repository.insertOutbox(jobId, ProblemJobProperties.PUBLISH_ROUTING,
                        jobId + "|" + itemId, now);
                }
            });
        } catch (DuplicateKeyException race) {
            return repository.findByIdempotency(userId, ProblemAsyncJobRepository.PUBLISH, key)
                .map(this::created).orElseThrow(() -> race);
        }
        return new ProblemAsyncJobCreatedVO(jobId, ProblemAsyncJobRepository.QUEUED);
    }

    public ProblemAsyncJobVO get(long userId, String jobId) {
        return ProblemAsyncJobVO.from(ownedJob(userId, jobId));
    }

    public List<ProblemAsyncJobVO> list(long userId, int limit, boolean activeOnly) {
        int safeLimit = Math.min(20, Math.max(1, limit));
        List<ProblemAsyncJobRepository.JobRecord> jobs = activeOnly
            ? repository.listActiveJobs(userId, safeLimit)
            : repository.listJobs(userId, safeLimit);
        return jobs.stream()
            .map(ProblemAsyncJobVO::from).toList();
    }

    public PageResult<ProblemPublishJobItemVO> items(long userId, String jobId, String status,
                                                    int pageNum, int pageSize) {
        ownedJob(userId, jobId);
        int current = Math.max(1, pageNum);
        int size = Math.min(100, Math.max(1, pageSize));
        int total = repository.countItems(jobId, status);
        List<ProblemPublishJobItemVO> records = repository.pageItems(jobId, status,
            (current - 1) * size, size).stream().map(ProblemPublishJobItemVO::from).toList();
        int pages = total == 0 ? 0 : (int) Math.ceil(total / (double) size);
        return new PageResult<>(records, total, size, current, pages);
    }

    public byte[] report(long userId, String jobId) {
        var job = ownedJob(userId, jobId);
        if (job.resultObjectKey() == null) throw new BizException(HttpStatus.NOT_FOUND, "该任务没有报告");
        return objectStore.get(job.resultObjectKey());
    }

    public ProblemAsyncJobVO cancel(long userId, String jobId) {
        var job = ownedJob(userId, jobId);
        if (job.terminal()) return ProblemAsyncJobVO.from(job);
        LocalDateTime now = LocalDateTime.now();
        repository.requestCancel(jobId, now);
        repository.cancelWaiting(jobId, now);
        if (ProblemAsyncJobRepository.QUEUED.equals(job.status())) {
            repository.cancelQueuedJob(jobId, now);
        }
        return ProblemAsyncJobVO.from(ownedJob(userId, jobId));
    }

    public ProblemAsyncJobVO retry(long userId, String jobId) {
        var job = ownedJob(userId, jobId);
        if (!ProblemAsyncJobRepository.PUBLISH.equals(job.type())) {
            throw new BizException("导入任务需修正文件后重新提交");
        }
        LocalDateTime now = LocalDateTime.now();
        transactionTemplate.executeWithoutResult(status -> {
            int revived = 0;
            for (var item : repository.findItems(jobId)) {
                if (repository.retryFailedItem(item.itemId(), now)) {
                    repository.insertOutbox(jobId, ProblemJobProperties.PUBLISH_ROUTING,
                        jobId + "|" + item.itemId(), now);
                    revived++;
                }
            }
            if (revived == 0) throw new BizException("没有可以重试的失败题目");
            repository.revivePublishJob(jobId, now);
        });
        return ProblemAsyncJobVO.from(ownedJob(userId, jobId));
    }

    private ProblemAsyncJobRepository.JobRecord ownedJob(long userId, String jobId) {
        return repository.findJob(jobId)
            .filter(job -> job.createdBy() == userId)
            .orElseThrow(() -> new BizException(HttpStatus.NOT_FOUND, "任务不存在"));
    }

    private static void validateImport(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new BizException("请选择要导入的 Excel 文件");
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new BizException("请上传 .xlsx 格式的 Excel 文件");
        }
        if (file.getSize() > MAX_IMPORT_BYTES) throw new BizException("导入文件不能超过 20MB");
    }

    private static String normalizeKey(String value) {
        String key = value == null || value.isBlank() ? UUID.randomUUID().toString() : value.strip();
        if (key.length() > 80) throw new BizException("Idempotency-Key 不能超过 80 个字符");
        return key;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private ProblemAsyncJobCreatedVO created(ProblemAsyncJobRepository.JobRecord job) {
        return new ProblemAsyncJobCreatedVO(job.jobId(), job.status());
    }
}
