package com.codeleap.diagnosis;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

@Data
@Table("ai_diagnosis_task")
public class AiDiagnosisTask {
    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long submissionId;
    private Long userId;
    private String status;
    private Integer attemptCount;
    private Integer maxAttempts;
    private LocalDateTime nextRetryAt;
    private String leaseOwner;
    private LocalDateTime leaseUntil;
    private String contextSnapshot;
    private String promptVersion;
    private String schemaVersion;
    private String modelName;
    private String errorCode;
    private String errorMessage;
    private String resultJson;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
}
