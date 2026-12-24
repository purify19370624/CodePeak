package com.codeleap.activity;

import java.time.LocalDate;
import java.util.List;

public record ActivityHeatmapVO(
        LocalDate startDate,
        LocalDate endDate,
        int year,
        List<Integer> availableYears,
        int totalSubmissions,
        int activeDays,
        int currentStreak,
        int longestStreak,
        int maxDailyCount,
        List<ActivityDay> days) {
}
