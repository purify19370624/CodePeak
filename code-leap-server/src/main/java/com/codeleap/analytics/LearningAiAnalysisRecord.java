package com.codeleap.analytics;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

@Data
@Table("learning_ai_analysis")
public class LearningAiAnalysisRecord {
    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long userId;
    private String analyticsSnapshotJson;
    private String analysisJson;
    private String modelName;
    private LocalDateTime createTime;
}
