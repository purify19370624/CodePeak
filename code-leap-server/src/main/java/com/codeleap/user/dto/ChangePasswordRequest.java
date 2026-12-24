package com.codeleap.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
    @NotBlank(message = "原密码不能为空") String oldPassword,
    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 64, message = "新密码长度 6-64")
    String newPassword,
    @NotBlank(message = "请输入邮箱验证码")
    @Pattern(regexp = "\\d{6}", message = "验证码为 6 位数字")
    String code
) {
}
