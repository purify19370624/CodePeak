package com.codeleap.user.controller;

import java.util.List;

import com.codeleap.common.ApiResponse;
import com.codeleap.common.PageResult;
import com.codeleap.user.dto.AssignRolesRequest;
import com.codeleap.user.dto.UserVO;
import com.codeleap.user.entity.SysRole;
import com.codeleap.user.service.UserService;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 整个 /admin/** 在 SecurityConfig 里要求 ADMIN 角色。 */
@RestController
@RequestMapping("/admin")
public class AdminController {

    private final UserService userService;

    public AdminController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/users")
    public ApiResponse<PageResult<UserVO>> users(@RequestParam(defaultValue = "1") int pageNum,
                                           @RequestParam(defaultValue = "10") int pageSize,
                                           @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(userService.pageUsers(pageNum, pageSize, keyword));
    }

    @PutMapping("/users/{id}/status")
    public ApiResponse<Void> setStatus(@PathVariable Long id, @RequestParam Integer status) {
        userService.setStatus(id, status);
        return ApiResponse.ok(null);
    }

    @PutMapping("/users/{id}/roles")
    public ApiResponse<Void> assignRoles(@PathVariable Long id, @Valid @RequestBody AssignRolesRequest req) {
        userService.assignRoles(id, req);
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/users/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        userService.deleteUser(id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/roles")
    public ApiResponse<List<SysRole>> roles() {
        return ApiResponse.ok(userService.roles());
    }
}
