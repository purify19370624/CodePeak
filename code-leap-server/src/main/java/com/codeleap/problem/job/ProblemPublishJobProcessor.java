package com.codeleap.problem.job;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import com.codeleap.common.BizException;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.version.ProblemVersionService;
import com.codeleap.problem.version.PublishContentChangedException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ProblemPublishJobProcessor {

    private static final Logger log = LoggerFactory.getLogger(ProblemPublishJobProcessor.class);

    private final ProblemAsyncJobRepository repository;
    private final ProblemJobStateService stateService;
    private final ProblemJobProperties properties;
    private final ProblemMapper problemMapper;
    private final ProblemVersionService versionService;

    public ProblemPublishJobProcessor(ProblemAsyncJobRepository repository,
                                      ProblemJobStateService stateService,
                                      ProblemJobProperties properties,
                                      ProblemMapper problemMapper,
                                      ProblemVersionService versionService) {
        this.repository = repository;
        this.stateService = stateService;
        this.properties = properties;
        this.problemMapper = problemMapper;
        this.versionService = versionService;
    }

    public void process(String jobId, String itemId) {
        var job = repository.findJob(jobId).orElse(null);
        var item = repository.findItem(itemId).orElse(null);
        if (job == null || item == null || !jobId.equals(item.jobId()) || job.terminal()
            || item.terminal()) return;
        if (repository.isCancelRequested(jobId)) {
            stateService.finishPublishItem(jobId, itemId, ProblemAsyncJobRepository.CANCELED,
                "CANCELED", "管理员已取消任务");
            return;
        }
        repository.startPublish(jobId, LocalDateTime.now());
        LocalDateTime now = LocalDateTime.now();
        if (!repository.claimItem(itemId, owner(), now, now.plus(properties.getLeaseDuration()))) return;
        item = repository.findItem(itemId).orElseThrow();

        try {
            Problem problem = problemMapper.selectOneById(item.problemId());
            if (problem == null) {
                finish(jobId, itemId, ProblemAsyncJobRepository.FAILED,
                    "PROBLEM_NOT_FOUND", "题目不存在或已删除");
                return;
            }
            if (problem.getPublishedVersionId() != null) {
                if (item.candidateVersionId() != null
                    && Objects.equals(problem.getPublishedVersionId(), item.candidateVersionId())) {
                    finish(jobId, itemId, ProblemAsyncJobRepository.PUBLISHED,
                        null, "验题通过并已发布");
                } else {
                    finish(jobId, itemId, ProblemAsyncJobRepository.SKIPPED,
                        "ALREADY_PUBLISHED", "已发布，无需重复操作");
                }
                return;
            }
            if (!Objects.equals(problem.getPublishedVersionId(), item.expectedVersionId())) {
                finish(jobId, itemId, ProblemAsyncJobRepository.CONFLICT,
                    "PUBLISH_CONFLICT", "题目已被其他任务发布，请刷新后重新提交");
                return;
            }

            Long candidateId = item.candidateVersionId();
            if (candidateId == null) {
                candidateId = versionService.snapshotCandidateForPublish(
                    item.problemId(), item.itemId(), item.expectedRevision());
                repository.setCandidate(itemId, candidateId);
            }

            boolean passed = versionService.validateCandidate(candidateId);
            if (!passed) {
                var version = versionService.version(candidateId);
                finish(jobId, itemId, ProblemAsyncJobRepository.VALIDATION_FAILED,
                    "VALIDATION_FAILED", version.getValidationMessage());
                return;
            }

            repository.updateItemStage(itemId, "PUBLISHING", LocalDateTime.now());
            ProblemVersionService.PublishOutcome outcome = versionService.publishFromJob(
                item.problemId(), candidateId, item.expectedVersionId());
            if (outcome == ProblemVersionService.PublishOutcome.CONFLICT) {
                finish(jobId, itemId, ProblemAsyncJobRepository.CONFLICT,
                    "PUBLISH_CONFLICT", "题目内容已被其他发布任务更新，请刷新后重新提交");
            } else {
                finish(jobId, itemId, ProblemAsyncJobRepository.PUBLISHED,
                    null, "验题通过并已发布");
            }
        } catch (PublishContentChangedException e) {
            finish(jobId, itemId, ProblemAsyncJobRepository.CONFLICT,
                "CONTENT_CHANGED", "题目已在提交发布任务后被修改，请确认内容后重新提交");
        } catch (BizException e) {
            finish(jobId, itemId, ProblemAsyncJobRepository.FAILED,
                "PREPARE_FAILED", safeMessage(e));
        } catch (Exception e) {
            log.warn("Problem publish item attempt failed: jobId={}, itemId={}, attempt={}",
                jobId, itemId, item.attemptCount(), e);
            if (item.attemptCount() >= job.maxAttempts()) {
                finish(jobId, itemId, ProblemAsyncJobRepository.FAILED,
                    "PUBLISH_UNAVAILABLE", safeMessage(e));
            } else {
                stateService.retryPublishItem(jobId, itemId, "PUBLISH_RETRY", safeMessage(e));
            }
        }
    }

    private void finish(String jobId, String itemId, String status, String code, String message) {
        stateService.finishPublishItem(jobId, itemId, status, code, message);
    }

    private static String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }

    private static String owner() {
        return "publish-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
