package com.codeleap.user.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.codeleap.user.entity.SysUser;

/** 对外返回的用户信息：不含 password / deleted。 */
public record UserVO(
    Long id,
    String username,
    String nickname,
    String email,
    String avatar,
    String signature,
    String location,
    LocalDate birthday,
    String workExperience,
    String educationExperience,
    String skillTags,
    Integer gender,
    Integer status,
    LocalDateTime lastLoginTime,
    LocalDateTime createTime,
    List<String> roles
) {

    public static UserVO of(SysUser u, List<String> roles) {
        return new UserVO(u.getId(), u.getUsername(), u.getNickname(), u.getEmail(), u.getAvatar(), u.getSignature(),
            u.getLocation(), u.getBirthday(), u.getWorkExperience(), u.getEducationExperience(), u.getSkillTags(),
            u.getGender(), u.getStatus(), u.getLastLoginTime(), u.getCreateTime(), roles);
    }
}
