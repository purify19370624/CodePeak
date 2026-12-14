package com.codeleap.problem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TagSaveRequest(
    @NotBlank(message = "知识点名称不能为空") @Size(max = 50, message = "知识点名称最长 50") String name,
    @Size(max = 255, message = "知识点说明最长 255") String description
) {
}
