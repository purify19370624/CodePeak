package com.codeleap.problem.dto;

import java.time.LocalDate;
import java.util.List;

public record DailyProblemVO(
        Long id,
        Integer problemNo,
        String title,
        Integer difficulty,
        String type,
        List<String> tags,
        long submissionCount,
        String basis,
        LocalDate recommendationDate,
        LocalDate sourceDate,
        int limitN,
        List<DailyProblemOptionVO> recommendations,
        String source) {

    public static final String VOLUME_SMOOTHED = "VOLUME_SMOOTHED";
    public static final String YESTERDAY_TOP = "YESTERDAY_TOP";
    public static final String COLD_START = "COLD_START";
    public static final String REUSE_PREVIOUS = "REUSE_PREVIOUS";
}
