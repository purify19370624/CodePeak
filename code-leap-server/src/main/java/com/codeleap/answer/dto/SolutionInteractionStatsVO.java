package com.codeleap.answer.dto;

public record SolutionInteractionStatsVO(
    long totalViews,
    long yesterdayViews,
    long totalLikes,
    long yesterdayLikes
) {
}
