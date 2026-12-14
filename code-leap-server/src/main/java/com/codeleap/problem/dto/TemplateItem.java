package com.codeleap.problem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 单条代码模板，language 如 cpp/java/python。 */
public record TemplateItem(
    @NotBlank(message = "模板语言不能为空") @Size(max = 20, message = "模板语言最长 20") String language,
    String code
) {
}
