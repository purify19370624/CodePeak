package com.codeleap.user.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** 表 sys_role：role_code 为 USER / ADMIN，即 Spring Security 的 ROLE_* 权限名。 */
@Data
@TableName("sys_role")
public class SysRole {

    @TableId
    private Long id;
    private String roleCode;
    private String roleName;
    private String description;
}
