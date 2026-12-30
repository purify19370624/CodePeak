package com.codeleap.diagnosis;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class AiDiagnosisOutbox {
    private Long id;
    private String eventId;
    private Long taskId;
    private String status;
    private Integer attemptCount;
    private LocalDateTime nextAttemptAt;
    private String lastError;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private LocalDateTime sentAt;
}
