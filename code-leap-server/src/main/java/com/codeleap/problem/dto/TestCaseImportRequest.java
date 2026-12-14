package com.codeleap.problem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 批量导入文本：用例之间用单独一行 === 分隔，用例内输入和输出之间用单独一行 --- 分隔。
 */
public record TestCaseImportRequest(
    @NotBlank(message = "导入内容不能为空") @Size(max = 1000000, message = "一次最多导入 1MB 文本") String text
) {
}
