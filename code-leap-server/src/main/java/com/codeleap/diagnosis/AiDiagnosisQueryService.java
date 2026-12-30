package com.codeleap.diagnosis;

import com.codeleap.common.BizException;
import com.codeleap.judge.JudgeSubmission;
import com.codeleap.judge.JudgeSubmissionMapper;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

@Service
public class AiDiagnosisQueryService {
    private final JudgeSubmissionMapper submissionMapper;
    private final AiDiagnosisTaskMapper taskMapper;
    private final AiDiagnosisResultMapper resultMapper;
    private final ObjectMapper objectMapper;
    private final AiDiagnosisProperties properties;

    public AiDiagnosisQueryService(JudgeSubmissionMapper submissionMapper,
                                   AiDiagnosisTaskMapper taskMapper, AiDiagnosisResultMapper resultMapper,
                                   ObjectMapper objectMapper,
                                   AiDiagnosisProperties properties) {
        this.submissionMapper = submissionMapper;
        this.taskMapper = taskMapper;
        this.resultMapper = resultMapper;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public AiDiagnosisVO get(Long userId, Long submissionId) {
        JudgeSubmission submission = submissionMapper.selectOneById(submissionId);
        if (submission == null || !userId.equals(submission.getUserId())) {
            throw new BizException(HttpStatus.NOT_FOUND, "提交记录不存在");
        }
        AiDiagnosisTask task = taskMapper.findBySubmissionId(submissionId);
        if (task == null) {
            return new AiDiagnosisVO(submissionId, "NONE", false, 0, 0, false, false, null, null,
                submission.getCreateTime(), null);
        }
        AiDiagnosisResult result = null;
        String resultJson = task.getResultJson();
        String resultPromptVersion = task.getPromptVersion();
        if (AiDiagnosisStatus.COMPLETED.name().equals(task.getStatus())) {
            try {
                AiDiagnosisResultRecord stored = resultMapper.findBySubmissionAndUser(submissionId, userId);
                if (stored != null && stored.getResultJson() != null && !stored.getResultJson().isBlank()) {
                    resultJson = stored.getResultJson();
                    resultPromptVersion = stored.getPromptVersion();
                }
            } catch (DataAccessException ignored) {
                // Before the result table migration completes, the completed task snapshot remains readable.
            }
        }
        if (AiDiagnosisStatus.COMPLETED.name().equals(task.getStatus()) && resultJson != null) {
            try {
                result = objectMapper.readValue(resultJson, AiDiagnosisResult.class);
            } catch (Exception ignored) {
                // A stored result was validated before completion; never expose malformed output.
            }
        }
        String status = "PENDING".equals(task.getStatus()) ? "QUEUED" : task.getStatus();
        boolean retrying = AiDiagnosisStatus.RETRY_WAIT.name().equals(status);
        boolean canRetry = AiDiagnosisStatus.FAILED.name().equals(status);
        boolean outdated = AiDiagnosisStatus.COMPLETED.name().equals(status)
            && !properties.getPromptVersion().equals(resultPromptVersion);
        String message = AiDiagnosisStatus.FAILED.name().equals(status)
            ? safeFailure(task.getErrorMessage()) : null;
        return new AiDiagnosisVO(submissionId, status, retrying,
            task.getAttemptCount() == null ? 0 : task.getAttemptCount(),
            task.getMaxAttempts() == null ? 0 : task.getMaxAttempts(), outdated, canRetry, message, result,
            task.getCreateTime(), task.getCompletedAt());
    }

    private static String safeFailure(String message) {
        return message == null || message.isBlank() ? "诊断暂时不可用，请稍后重新提交代码" : message;
    }
}
