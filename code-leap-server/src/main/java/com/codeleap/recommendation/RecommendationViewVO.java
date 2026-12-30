package com.codeleap.recommendation;

import java.time.LocalDateTime;

/** 推荐页只读取该视图；PENDING 表示首次结果尚未由定时任务生成。 */
public record RecommendationViewVO(
    String status,
    RecommendationResultVO recommendation,
    LocalDateTime checkedAt
) {
    public static final String READY = "READY";
    public static final String PENDING = "PENDING";

    public static RecommendationViewVO ready(RecommendationResultVO recommendation, LocalDateTime checkedAt) {
        return new RecommendationViewVO(READY, recommendation, checkedAt);
    }

    public static RecommendationViewVO pending(LocalDateTime checkedAt) {
        return new RecommendationViewVO(PENDING, null, checkedAt);
    }
}
