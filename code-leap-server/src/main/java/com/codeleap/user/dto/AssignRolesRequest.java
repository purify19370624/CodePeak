package com.codeleap.user.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;

/** 角色分配请求：roleCodes 为 sys_role.role_code，如 ["USER","ADMIN"]。 */
public record AssignRolesRequest(
    @NotEmpty(message = "至少保留一个角色") List<String> roleCodes
) {
}
