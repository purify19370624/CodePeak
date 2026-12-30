package com.codeleap.recommendation;

public record FocusPointVO(
    long tagId,
    String tagName,
    double passRate,
    int practicedProblems,
    int passedProblems,
    int recentAiDiagnoses,
    String dominantErrorType,
    String dominantErrorTypeLabel,
    double priorityScore
) {
}
