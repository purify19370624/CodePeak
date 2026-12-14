package com.codeleap.user.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** 表 sys_user_role：用户与角色的多对多关联。 */
@Data
@TableName("sys_user_role")
public class SysUserRole {

    @TableId
    private Long id;
    private Long userId;
    private Long roleId;
}
