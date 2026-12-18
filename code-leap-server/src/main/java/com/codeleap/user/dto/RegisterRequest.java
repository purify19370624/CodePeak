package com.codeleap.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
    @NotBlank(message = "用户名不能为空") @Size(min = 3, max = 50, message = "用户名长度 3-50") String username,
    @NotBlank(message = "密码不能为空") @Size(min = 6, max = 64, message = "密码长度 6-64") String password,
    @Size(max = 50, message = "昵称最长 50") String nickname,
    @NotBlank(message = "请输入邮箱") @Email(message = "邮箱格式不正确") @Size(max = 100, message = "邮箱最长 100") String email,
    @NotBlank(message = "请输入验证码") @Pattern(regexp = "\\d{6}", message = "验证码为 6 位数字") String code
) {
}
