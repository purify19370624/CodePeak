package com.codeleap.answer.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 管理员维护参考答案。 */
public record ReferenceAnswerSaveRequest(
    @NotBlank(message = "参考答案不能为空")
    @Size(max = 100000, message = "参考答案最长 100000 个字符")
    String referenceAnswer,
    @NotNull(message = "五语言参考答案不能为空") Map<String, String> solutions
) {
}
