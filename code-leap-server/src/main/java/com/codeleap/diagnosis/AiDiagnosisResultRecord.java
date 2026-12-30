package com.codeleap.diagnosis;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class AiDiagnosisResultRecord {
    private Long id;
    private Long taskId;
    private Long submissionId;
    private Long userId;
    private String primaryCategory;
    private String evidenceSufficiency;
    private String resultJson;
    private String promptVersion;
    private String modelName;
    private String schemaVersion;
    private LocalDateTime createTime;
}
