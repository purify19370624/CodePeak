package com.codeleap.analytics;

import java.util.List;

public record RecommendedProblemVO(
    Long problemId,
    Integer problemNo,
    String title,
    int difficulty,
    String difficultyLabel,
    List<String> matchedKnowledgePoints,
    double recommendationScore
) {
}
