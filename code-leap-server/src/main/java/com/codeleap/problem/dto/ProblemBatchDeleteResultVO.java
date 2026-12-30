package com.codeleap.problem.dto;

import java.util.List;

public record ProblemBatchDeleteResultVO(
    int deletedCount,
    int failedCount,
    List<Item> results
) {

    public record Item(Long problemId, String title, boolean success, String message) {
    }
}
