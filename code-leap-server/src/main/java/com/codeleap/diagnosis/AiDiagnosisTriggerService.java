package com.codeleap.diagnosis;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import com.codeleap.common.BizException;
import com.codeleap.judge.JudgeSubmission;
import com.codeleap.judge.JudgeSubmissionMapper;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AiDiagnosisTriggerService {
    private final JudgeSubmissionMapper submissionMapper;
    private final AiDiagnosisTaskMapper taskMapper;
    private final AiDiagnosisOutboxMapper outboxMapper;
    private final AiDiagnosisResultMapper resultMapper;
    private final AiDiagnosisQueryService queryService;
    private final AiDiagnosisDispatcher dispatcher;
    private final AiDiagnosisProperties properties;
    private final TransactionTemplate transactions;

    public AiDiagnosisTriggerService(JudgeSubmissionMapper submissionMapper,
                                     AiDiagnosisTaskMapper taskMapper,
                                     AiDiagnosisOutboxMapper outboxMapper,
                                     AiDiagnosisResultMapper resultMapper,
                                     AiDiagnosisQueryService queryService,
                                     AiDiagnosisDispatcher dispatcher,
                                     AiDiagnosisProperties properties,
                                     PlatformTransactionManager transactionManager) {
        this.submissionMapper = submissionMapper;
        this.taskMapper = taskMapper;
        this.outboxMapper = outboxMapper;
        this.resultMapper = resultMapper;
        this.queryService = queryService;
        this.dispatcher = dispatcher;
        this.properties = properties;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    public TriggerResult trigger(Long userId, Long submissionId) {
        JudgeSubmission submission = submissionMapper.selectOneById(submissionId);
        if (submission == null || !userId.equals(submission.getUserId())) {
            throw new BizException(HttpStatus.NOT_FOUND, "提交记录不存在");
        }
        if (!AiDiagnosisEligibility.accepts(submission.getStatus())) {
            throw new BizException(HttpStatus.CONFLICT, "当前判题结果不支持 AI 错误归因");
        }
        AtomicBoolean queued = new AtomicBoolean();
        AtomicLong taskId = new AtomicLong();
        transactions.executeWithoutResult(status -> {
            LocalDateTime now = LocalDateTime.now();
            AiDiagnosisTask task = taskMapper.findBySubmissionId(submissionId);
            if (task == null) {
                int inserted = taskMapper.insertIfAbsent(submissionId, userId,
                    Math.max(1, properties.getMaxAttempts()), now);
                if (inserted == 1) {
                    task = taskMapper.findBySubmissionId(submissionId);
                    outboxMapper.insert(task.getId(), now);
                    queued.set(true);
                }
            } else if (AiDiagnosisStatus.FAILED.name().equals(task.getStatus())
                && taskMapper.resetFailed(task.getId(), now) == 1) {
                outboxMapper.insert(task.getId(), now);
                queued.set(true);
            } else if (AiDiagnosisStatus.COMPLETED.name().equals(task.getStatus())
                && !properties.getPromptVersion().equals(task.getPromptVersion())
                && taskMapper.resetCompletedForPrompt(task.getId(), properties.getPromptVersion(),
                    properties.getSchemaVersion(), properties.getModel().getName(), now) == 1) {
                resultMapper.deleteTagsByTaskId(task.getId());
                resultMapper.deleteByTaskId(task.getId());
                outboxMapper.insert(task.getId(), now);
                queued.set(true);
            }
            AiDiagnosisTask current = taskMapper.findBySubmissionId(submissionId);
            if (current != null) {
                taskId.set(current.getId());
            }
        });
        if (queued.get() && taskId.get() > 0) {
            dispatcher.wake(taskId.get());
        }
        return new TriggerResult(queryService.get(userId, submissionId), queued.get());
    }

    public record TriggerResult(AiDiagnosisVO diagnosis, boolean accepted) {
    }
}
