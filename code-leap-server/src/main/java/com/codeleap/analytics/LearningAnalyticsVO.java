package com.codeleap.analytics;

import java.time.LocalDate;
import java.util.List;

public record LearningAnalyticsVO(
    Summary summary,
    List<KnowledgePoint> knowledgePoints,
    List<ErrorType> errorDistribution,
    List<TrendPoint> practiceTrend
) {
    public record Summary(
        int practicedProblems,
        int passedProblems,
        int totalSubmissions,
        int acceptedSubmissions,
        double problemPassRate,
        double submissionPassRate,
        double firstSubmissionPassRate,
        int submissionsLast7Days,
        int activeDaysLast7Days
    ) {
    }

    public record KnowledgePoint(
        Long tagId,
        String tagName,
        String description,
        int practicedProblems,
        int passedProblems,
        int firstSubmissionPassed,
        double passRate,
        double firstSubmissionPassRate,
        double masteryScore,
        String masteryLevel,
        String masteryLabel,
        boolean insufficientSample
    ) {
    }

    public record ErrorType(String status, int count) {
    }

    public record TrendPoint(LocalDate date, int submissions, int accepted) {
    }
}
