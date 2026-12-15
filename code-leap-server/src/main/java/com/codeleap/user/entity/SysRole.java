package com.codeleap.user.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 表 sys_role：role_code 为 USER / ADMIN，即 Spring Security 的 ROLE_* 权限名。 */
@Data
@Table("sys_role")
public class SysRole {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private String roleCode;
    private String roleName;
    private String description;
}
