package com.codeleap.diagnosis;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class AiDiagnosisHistoryRow {
    private Long submissionId;
    private Long problemId;
    private String problemTitle;
    private String judgeStatus;
    private LocalDateTime createTime;
    private String taskStatus;
    private String resultJson;
    private Integer attemptCount;
    private Integer maxAttempts;
    private String errorMessage;
    private LocalDateTime nextRetryAt;
}
