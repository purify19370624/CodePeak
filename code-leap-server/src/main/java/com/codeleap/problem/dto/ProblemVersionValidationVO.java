package com.codeleap.problem.dto;

public record ProblemVersionValidationVO(
    String language,
    String status,
    Integer passedCases,
    Integer totalCases,
    Integer timeUsedMs,
    String message
) {
}
