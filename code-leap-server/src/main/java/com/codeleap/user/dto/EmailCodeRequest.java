package com.codeleap.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record EmailCodeRequest(
    @NotBlank(message = "请输入邮箱")
    @Email(message = "邮箱格式不正确")
    @Size(max = 100, message = "邮箱最长 100")
    String email,

    @NotNull(message = "请选择验证码用途")
    EmailCodePurpose purpose,

    @Size(max = 64, message = "原密码最长 64")
    String oldPassword,

    @Size(max = 128, message = "邮箱更换凭证格式不正确")
    String changeToken
) {
}
