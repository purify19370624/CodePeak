package com.codeleap.problem.dto;

import java.util.List;

public record ProblemBatchPublishResultVO(
    int publishedCount,
    int skippedCount,
    int failedCount,
    List<Item> results
) {

    public record Item(
        Long problemId,
        String title,
        boolean success,
        boolean published,
        Long versionId,
        Integer problemNo,
        String message
    ) {
    }
}
