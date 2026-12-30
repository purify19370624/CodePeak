package com.codeleap.recommendation;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class RecommendationSnapshotRow {
    private Long userId;
    private String payloadJson;
    private Long changeVersion;
    private LocalDateTime computedAt;
    private LocalDateTime updatedAt;
}
