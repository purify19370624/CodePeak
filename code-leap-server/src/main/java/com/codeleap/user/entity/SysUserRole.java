package com.codeleap.user.entity;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 表 sys_user_role：用户与角色的多对多关联。 */
@Data
@Table("sys_user_role")
public class SysUserRole {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long userId;
    private Long roleId;
}
