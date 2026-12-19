package com.codeleap.answer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 发布用户题解时的请求体。 */
public record ProblemSolutionCreateRequest(
    @NotBlank(message = "题解标题不能为空")
    @Size(max = 100, message = "题解标题不能超过 100 个字符")
    String title,

    @NotBlank(message = "题解正文不能为空")
    @Size(max = 20000, message = "题解正文不能超过 20000 个字符")
    String content,

    @NotBlank(message = "请选择编程语言")
    @Size(max = 20, message = "编程语言不合法")
    String language,

    @Size(max = 100000, message = "题解代码不能超过 100000 个字符")
    String code
) {
}
