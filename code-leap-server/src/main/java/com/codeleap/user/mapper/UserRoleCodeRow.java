package com.codeleap.user.mapper;

import lombok.Data;

/** 批量查询用户角色时的投影行。 */
@Data
public class UserRoleCodeRow {
    private Long userId;
    private String roleCode;
}
