package com.codeleap.problem.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProblemBatchDeleteRequest(
    @NotEmpty(message = "请选择要删除的题目")
    @Size(max = 100, message = "一次最多删除 100 道题目")
    List<@NotNull(message = "题目 ID 不能为空") Long> problemIds
) {
}
