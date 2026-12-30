package com.codeleap.recommendation;

import java.util.List;

public record RecommendedProblemVO(
    Long problemId,
    Integer problemNo,
    String title,
    int difficulty,
    String difficultyLabel,
    List<String> knowledgePoints,
    List<String> matchedKnowledgePoints,
    double recommendationScore,
    double knowledgeMatchScore,
    double difficultyMatchScore,
    Double errorTypeMatchScore,
    String reason
) {
}
