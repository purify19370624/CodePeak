package com.codeleap.diagnosis;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class AiDiagnosisWorker {
    private static final Logger log = LoggerFactory.getLogger(AiDiagnosisWorker.class);
    private final AiDiagnosisTaskMapper taskMapper;
    private final AiDiagnosisContextBuilder contextBuilder;
    private final AiDiagnosisModelClient modelClient;
    private final AiDiagnosisCompletionService completionService;
    private final AiDiagnosisProperties properties;
    private final ObjectMapper objectMapper;
    private final String owner = UUID.randomUUID().toString();

    public AiDiagnosisWorker(AiDiagnosisTaskMapper taskMapper, AiDiagnosisContextBuilder contextBuilder,
                             AiDiagnosisModelClient modelClient,
                             AiDiagnosisCompletionService completionService, AiDiagnosisProperties properties,
                             ObjectMapper objectMapper) {
        this.taskMapper = taskMapper;
        this.contextBuilder = contextBuilder;
        this.modelClient = modelClient;
        this.completionService = completionService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public void process(Long taskId) {
        LocalDateTime now = LocalDateTime.now();
        int leaseSeconds = Math.max(30, properties.getLeaseSeconds());
        if (taskMapper.claim(taskId, owner, now.plusSeconds(leaseSeconds), now) != 1) {
            return;
        }
        AiDiagnosisTask task = taskMapper.selectOneById(taskId);
        if (task == null) return;
        int attempt = task.getAttemptCount();
        try {
            String snapshot = task.getContextSnapshot();
            if (snapshot == null || snapshot.isBlank()) {
                snapshot = contextBuilder.snapshot(task.getSubmissionId());
                taskMapper.saveContext(taskId, snapshot, properties.getPromptVersion(),
                    modelClient.modelName(), properties.getSchemaVersion(), LocalDateTime.now());
            }
            AiDiagnosisContext context = contextBuilder.parse(snapshot);
            AiDiagnosisResult result = modelClient.diagnose(context);
            boolean updated = completionService.complete(task, owner, attempt, context, result,
                objectMapper.writeValueAsString(result), properties.getPromptVersion(), modelClient.modelName(),
                properties.getSchemaVersion(), LocalDateTime.now());
            if (!updated) {
                log.warn("AI diagnosis result ignored after lease changed: task={}, attempt={}", taskId, attempt);
            }
        } catch (AiDiagnosisException e) {
            fail(task, attempt, e.code(), e.publicMessage(), e.retryable());
        } catch (IllegalStateException e) {
            fail(task, attempt, "CONTEXT_UNAVAILABLE", "题目资料不可用，无法生成诊断", false);
        } catch (Exception e) {
            log.warn("AI diagnosis attempt failed: task={}, attempt={}, type={}",
                taskId, attempt, e.getClass().getSimpleName());
            fail(task, attempt, "PROCESSING_ERROR", "诊断处理暂时失败，系统将自动重试", true);
        }
    }

    private void fail(AiDiagnosisTask task, int attempt, String code, String publicMessage, boolean retryable) {
        LocalDateTime now = LocalDateTime.now();
        boolean retry = retryable && attempt < task.getMaxAttempts();
        LocalDateTime nextRetry = retry ? now.plusSeconds(retryDelaySeconds(attempt)) : null;
        String message = retry ? "本次诊断失败，系统将自动重试"
            : (retryable ? "AI 诊断暂时不可用，请稍后重新提交代码" : publicMessage);
        int updated = taskMapper.fail(task.getId(), owner, attempt, code, message, nextRetry, now);
        if (updated == 0) {
            log.warn("AI diagnosis failure ignored after lease changed: task={}, attempt={}", task.getId(), attempt);
        }
    }

    private int retryDelaySeconds(int attempt) {
        long base = Math.max(1, properties.getRetryBaseSeconds());
        long exponent = Math.max(0, Math.min(10, attempt - 1));
        long delay = Math.min(Math.max(base, properties.getRetryMaxSeconds()), base * (1L << exponent));
        long jitter = delay <= 1 ? 0 : ThreadLocalRandom.current().nextLong(Math.max(1, delay / 5));
        return (int) Math.min(Integer.MAX_VALUE, delay + jitter);
    }
}
