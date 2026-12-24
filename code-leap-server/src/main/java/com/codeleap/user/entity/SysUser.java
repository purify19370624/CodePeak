package com.codeleap.user.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 表 sys_user：password 存 BCrypt 哈希，status 0 正常 1 禁用。 */
@Data
@Table("sys_user")
public class SysUser {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private String username;
    private String password;
    private String nickname;
    private String email;
    private String avatar;
    private String signature;
    private String location;
    private LocalDate birthday;
    private String workExperience;
    private String educationExperience;
    private String skillTags;
    private Integer gender;
    private Integer status;
    private LocalDateTime lastLoginTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @Column(isLogicDelete = true)
    private Integer deleted;

    public boolean isEnabled() {
        return status != null && status == 0;
    }
}
