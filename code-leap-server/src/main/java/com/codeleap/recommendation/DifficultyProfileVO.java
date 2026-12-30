package com.codeleap.recommendation;

public record DifficultyProfileVO(
    int targetDifficulty,
    String targetDifficultyLabel,
    int recentSubmissionCount,
    double recentWeightedPassRate,
    String summary
) {
}
