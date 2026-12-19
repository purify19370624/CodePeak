package com.codeleap.problem.dto;

import java.util.List;

public record DailyRecommendationPlan(
        DailyRecommendationConfig config,
        List<DailyProblemRow> candidates) {
}
