package com.codeleap.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
    @NotBlank(message = "用户名不能为空") @Size(max = 50, message = "用户名最长 50") String username,
    @NotBlank(message = "密码不能为空") @Size(max = 64, message = "密码最长 64") String password
) {
}
