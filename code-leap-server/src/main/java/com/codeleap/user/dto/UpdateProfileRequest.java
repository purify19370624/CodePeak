package com.codeleap.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** 只开放这 4 个字段：用户名和密码走各自的接口，不能在这里改。 */
public record UpdateProfileRequest(
    @Size(max = 50, message = "昵称最长 50") String nickname,
    @Email(message = "邮箱格式不正确") @Size(max = 100, message = "邮箱最长 100") String email,
    @Size(max = 500, message = "头像地址最长 500") String avatar,
    @Min(value = 0, message = "性别只能是 0/1/2") @Max(value = 2, message = "性别只能是 0/1/2") Integer gender
) {
}
