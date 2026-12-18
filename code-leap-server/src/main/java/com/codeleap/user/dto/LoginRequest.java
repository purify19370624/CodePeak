package com.codeleap.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequest(
    @Size(max = 100, message = "账号最长 100") String username,
    @Size(max = 64, message = "密码最长 64") String password,
    @Email(message = "邮箱格式不正确") @Size(max = 100, message = "邮箱最长 100") String email,
    @Pattern(regexp = "\\d{6}", message = "验证码为 6 位数字") String code
) {
}
