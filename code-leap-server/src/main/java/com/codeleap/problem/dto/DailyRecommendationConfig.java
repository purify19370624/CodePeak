package com.codeleap.problem.dto;

import java.time.LocalDate;

public record DailyRecommendationConfig(
        LocalDate configDate,
        int limitN,
        long yesterdaySubmissions,
        String algorithmMode,
        Integer previousLimitN,
        LocalDate sourceDate,
        int candidateCount) {

    public static DailyRecommendationConfig from(DailyRecommendationConfigRow row) {
        return new DailyRecommendationConfig(
            row.getConfigDate(),
            row.getLimitN(),
            row.getYesterdaySubmissions() == null ? 0L : row.getYesterdaySubmissions(),
            row.getAlgorithmMode(),
            row.getPreviousLimitN(),
            row.getSourceDate(),
            row.getCandidateCount() == null ? 0 : row.getCandidateCount());
    }
}
