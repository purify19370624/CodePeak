package com.codeleap.recommendation;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class RecommendationRefreshTaskRow {
    private Long userId;
    private Long changeVersion;
    private LocalDateTime firstChangedAt;
    private LocalDateTime lastChangedAt;
    private String leaseOwner;
    private LocalDateTime leaseUntil;
    private Integer attemptCount;
    private String lastError;
}
