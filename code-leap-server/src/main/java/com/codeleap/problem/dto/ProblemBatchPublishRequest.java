package com.codeleap.problem.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProblemBatchPublishRequest(
    @NotEmpty(message = "请选择要发布的题目")
    @Size(max = 50, message = "一次最多发布 50 道题目")
    List<@NotNull(message = "题目 ID 不能为空") Long> problemIds
) {
}
