package com.codeleap.recommendation;

import java.time.LocalDateTime;
import java.util.List;

public record RecommendationResultVO(
    LocalDateTime generatedAt,
    String scoringMode,
    String scoringModeLabel,
    ScoringWeightsVO configuredWeights,
    ScoringWeightsVO effectiveWeights,
    DifficultyProfileVO difficultyProfile,
    List<FocusPointVO> focusPoints,
    List<RecommendedProblemVO> recommendations,
    String message,
    Integer algorithmVersion
) {
    /** 旧快照没有版本字段，反序列化后为 0，会自动进入待刷新队列。 */
    public static final int CURRENT_ALGORITHM_VERSION = 2;

    boolean isCurrentAlgorithm() {
        return algorithmVersion != null && algorithmVersion == CURRENT_ALGORITHM_VERSION;
    }
}
