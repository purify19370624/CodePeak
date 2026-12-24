package com.codeleap.user.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** 用户名和密码走各自的接口；头像只能通过专用上传接口修改。 */
public record UpdateProfileRequest(
    @Size(max = 50, message = "昵称最长 50") String nickname,
    @Size(max = 500, message = "头像地址最长 500") String avatar,
    @Size(max = 120, message = "个性签名最长 120 个字符") String signature,
    @Size(max = 100, message = "现居地最长 100 个字符") String location,
    LocalDate birthday,
    @Size(max = 1000, message = "工作经历最长 1000 个字符") String workExperience,
    @Size(max = 1000, message = "教育经历最长 1000 个字符") String educationExperience,
    @Size(max = 255, message = "技能标签最长 255 个字符") String skillTags,
    @Min(value = 0, message = "性别只能是 0/1/2") @Max(value = 2, message = "性别只能是 0/1/2") Integer gender
) {
}
