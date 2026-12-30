package com.codeleap.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ChangeEmailRequest(
    @NotBlank(message = "邮箱更换验证已失效，请重新验证原邮箱")
    @Size(max = 128, message = "邮箱更换凭证格式不正确")
    String ticket,

    @NotBlank(message = "请输入新邮箱")
    @Email(message = "新邮箱格式不正确")
    @Size(max = 100, message = "新邮箱最长 100")
    String newEmail,

    @NotBlank(message = "请输入新邮箱验证码")
    @Pattern(regexp = "\\d{6}", message = "验证码为 6 位数字")
    String code
) {
}
