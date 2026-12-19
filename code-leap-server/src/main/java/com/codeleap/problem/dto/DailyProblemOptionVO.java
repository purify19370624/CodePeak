package com.codeleap.problem.dto;

import java.util.List;

public record DailyProblemOptionVO(
        Long id,
        Integer problemNo,
        String title,
        Integer difficulty,
        String type,
        List<String> tags) {

    public static DailyProblemOptionVO of(DailyProblemRow row) {
        return new DailyProblemOptionVO(row.getId(), row.getProblemNo(), row.getTitle(), row.getDifficulty(), row.getType(),
            row.getTags() == null ? List.of() : List.copyOf(row.getTags()));
    }
}
