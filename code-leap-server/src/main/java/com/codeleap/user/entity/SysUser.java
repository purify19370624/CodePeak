package com.codeleap.user.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** 表 sys_user：password 存 BCrypt 哈希，status 0 正常 1 禁用。 */
@Data
@TableName("sys_user")
public class SysUser {

    @TableId
    private Long id;
    private String username;
    private String password;
    private String nickname;
    private String email;
    private String avatar;
    private Integer gender;
    private Integer status;
    private LocalDateTime lastLoginTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer deleted;

    public boolean isEnabled() {
        return status != null && status == 0;
    }
}
