package com.codeleap.problem.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ProblemVersionVO(
    Long id,
    Long problemId,
    Integer versionNo,
    String status,
    String validationStatus,
    String validationMessage,
    LocalDateTime createTime,
    LocalDateTime publishedAt,
    List<ProblemVersionValidationVO> validations
) {
}
