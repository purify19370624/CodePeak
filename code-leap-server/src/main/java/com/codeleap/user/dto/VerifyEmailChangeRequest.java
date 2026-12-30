package com.codeleap.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VerifyEmailChangeRequest(
    @NotBlank(message = "请输入原邮箱验证码")
    @Pattern(regexp = "\\d{6}", message = "验证码为 6 位数字")
    String code
) {
}
