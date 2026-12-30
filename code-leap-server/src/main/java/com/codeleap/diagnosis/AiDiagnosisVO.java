package com.codeleap.diagnosis;

import java.time.LocalDateTime;

public record AiDiagnosisVO(Long submissionId, String status, boolean retrying, int attemptCount,
                            int maxAttempts, boolean outdated, boolean canRetry, String message, AiDiagnosisResult result,
                            LocalDateTime createdAt, LocalDateTime completedAt) {
}
