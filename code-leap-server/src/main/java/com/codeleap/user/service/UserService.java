package com.codeleap.user.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.codeleap.common.BizException;
import com.codeleap.security.JwtService;
import com.codeleap.security.AuthCacheService;
import com.codeleap.user.dto.AssignRolesRequest;
import com.codeleap.user.dto.ChangePasswordRequest;
import com.codeleap.user.dto.LoginRequest;
import com.codeleap.user.dto.LoginResponse;
import com.codeleap.user.dto.RegisterRequest;
import com.codeleap.user.dto.UpdateProfileRequest;
import com.codeleap.user.dto.UserVO;
import com.codeleap.user.entity.SysRole;
import com.codeleap.user.entity.SysUser;
import com.codeleap.user.entity.SysUserRole;
import com.codeleap.user.mapper.SysRoleMapper;
import com.codeleap.user.mapper.SysUserMapper;
import com.codeleap.user.mapper.SysUserRoleMapper;
import com.codeleap.user.mapper.UserRoleCodeRow;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class UserService {

    private static final String ROLE_USER = "USER";
    private static final String ROLE_ADMIN = "ADMIN";

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginRateLimiter loginRateLimiter;
    private final UserSessionService sessionService;
    private final AuthCacheService authCache;
    private final String dummyPasswordHash;

    public UserService(SysUserMapper userMapper, SysRoleMapper roleMapper, SysUserRoleMapper userRoleMapper,
                       PasswordEncoder passwordEncoder, JwtService jwtService,
                       LoginRateLimiter loginRateLimiter, UserSessionService sessionService,
                       AuthCacheService authCache) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginRateLimiter = loginRateLimiter;
        this.sessionService = sessionService;
        this.authCache = authCache;
        // 用户不存在时也执行一次 BCrypt，避免通过响应耗时判断账号是否存在。
        this.dummyPasswordHash = passwordEncoder.encode("codeleap-login-timing-placeholder");
    }

    @Transactional
    public UserVO register(RegisterRequest req) {
        String username = req.username().trim();
        if (userMapper.selectCount(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username)) > 0) {
            throw new BizException("用户名已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(req.password()));
        user.setNickname(StringUtils.hasText(req.nickname()) ? req.nickname().trim() : username);
        user.setEmail(blankToNull(req.email()));
        user.setGender(0);
        user.setStatus(0);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            // 并发注册同一用户名，或邮箱被占用
            throw new BizException("用户名或邮箱已被占用");
        }
        SysRole role = roleMapper.selectOne(Wrappers.<SysRole>lambdaQuery().eq(SysRole::getRoleCode, ROLE_USER));
        SysUserRole link = new SysUserRole();
        link.setUserId(user.getId());
        link.setRoleId(role.getId());
        userRoleMapper.insert(link);
        return UserVO.of(userMapper.selectById(user.getId()), List.of(ROLE_USER));
    }

    public LoginSession login(LoginRequest req, String clientIp, String userAgent) {
        String username = req.username().trim();
        loginRateLimiter.assertAllowed(username, clientIp);
        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
        String storedHash = user == null ? dummyPasswordHash : user.getPassword();
        boolean passwordMatches = passwordEncoder.matches(req.password(), storedHash);
        // 用户不存在和密码错误给同一句，避免枚举账号
        if (user == null || !passwordMatches) {
            loginRateLimiter.recordFailure(username, clientIp);
            throw new BizException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }
        if (!user.isEnabled()) {
            throw new BizException(HttpStatus.FORBIDDEN, "账号已被禁用");
        }
        loginRateLimiter.reset(username, clientIp);
        LocalDateTime now = LocalDateTime.now();
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
            .eq(SysUser::getId, user.getId())
            .set(SysUser::getLastLoginTime, now));
        user.setLastLoginTime(now);
        UserSessionService.CreatedSession session = sessionService.create(user.getId(), clientIp, userAgent);
        List<String> roles = userRoleMapper.selectRoleCodes(user.getId());
        authCache.put(session.sessionId(), AuthCacheService.context(
            user.getId(), user.getPassword(), user.isEnabled(), roles, session.expiresAt()), session.expiresAt());
        LoginResponse response = new LoginResponse(
            jwtService.issue(user.getId(), user.getPassword(), session.sessionId()),
            UserVO.of(user, roles));
        return new LoginSession(response, session.refreshCookieValue());
    }

    public LoginSession refresh(String refreshCookie, String clientIp, String userAgent) {
        UserSessionService.RotatedSession session = sessionService.rotate(refreshCookie, clientIp, userAgent);
        SysUser user = require(session.userId());
        if (!user.isEnabled()) {
            sessionService.revokeAllForUser(user.getId());
            throw new BizException(HttpStatus.FORBIDDEN, "账号已被禁用");
        }
        List<String> roles = userRoleMapper.selectRoleCodes(user.getId());
        authCache.put(session.sessionId(), AuthCacheService.context(
            user.getId(), user.getPassword(), user.isEnabled(), roles, session.expiresAt()), session.expiresAt());
        LoginResponse response = new LoginResponse(
            jwtService.issue(user.getId(), user.getPassword(), session.sessionId()),
            UserVO.of(user, roles));
        return new LoginSession(response, session.refreshCookieValue());
    }

    public void logout(String refreshCookie) {
        sessionService.revoke(refreshCookie);
    }

    public UserVO current() {
        Long id = currentId();
        return UserVO.of(require(id), userRoleMapper.selectRoleCodes(id));
    }

    /** PUT 语义：请求里这 4 个字段整体替换，不传等于清空。 */
    public UserVO updateProfile(UpdateProfileRequest req) {
        Long id = currentId();
        try {
            userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, id)
                .set(SysUser::getNickname, blankToNull(req.nickname()))
                .set(SysUser::getEmail, blankToNull(req.email()))
                .set(SysUser::getAvatar, blankToNull(req.avatar()))
                .set(SysUser::getGender, req.gender() == null ? 0 : req.gender()));
        } catch (DuplicateKeyException e) {
            throw new BizException("邮箱已被占用");
        }
        return UserVO.of(require(id), userRoleMapper.selectRoleCodes(id));
    }

    /** 改完密码旧 token 全部失效（指纹变了），前端需要重新登录。 */
    @Transactional
    public void changePassword(ChangePasswordRequest req) {
        Long id = currentId();
        SysUser user = require(id);
        if (!passwordEncoder.matches(req.oldPassword(), user.getPassword())) {
            throw new BizException("原密码不正确");
        }
        if (passwordEncoder.matches(req.newPassword(), user.getPassword())) {
            throw new BizException("新密码不能与原密码相同");
        }
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
            .eq(SysUser::getId, id)
            .set(SysUser::getPassword, passwordEncoder.encode(req.newPassword())));
        sessionService.revokeAllForUser(id);
    }

    public Page<UserVO> pageUsers(int pageNum, int pageSize, String keyword) {
        int size = Math.min(Math.max(pageSize, 1), 100);
        LambdaQueryWrapper<SysUser> query = Wrappers.<SysUser>lambdaQuery()
            .and(StringUtils.hasText(keyword), q -> q.like(SysUser::getUsername, keyword)
                .or()
                .like(SysUser::getNickname, keyword))
            .orderByDesc(SysUser::getId);
        Page<SysUser> page = userMapper.selectPage(new Page<>(Math.max(pageNum, 1), size), query);
        List<Long> ids = page.getRecords().stream().map(SysUser::getId).toList();
        Map<Long, List<String>> rolesByUser = new HashMap<>();
        if (!ids.isEmpty()) {
            for (UserRoleCodeRow row : userRoleMapper.selectRolesByUserIds(ids)) {
                rolesByUser.computeIfAbsent(row.getUserId(), ignored -> new ArrayList<>()).add(row.getRoleCode());
            }
        }
        List<UserVO> rows = page.getRecords().stream()
            .map(u -> UserVO.of(u, rolesByUser.getOrDefault(u.getId(), List.of())))
            .toList();
        Page<UserVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(rows);
        return result;
    }

    @Transactional
    public void setStatus(Long targetId, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("状态只能是 0（正常）或 1（禁用）");
        }
        require(targetId);
        if (targetId.equals(currentId()) && status == 1) {
            throw new BizException("不能禁用自己");
        }
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
            .eq(SysUser::getId, targetId)
            .set(SysUser::getStatus, status));
        if (status == 1) {
            sessionService.revokeAllForUser(targetId);
        }
    }

    @Transactional
    public void assignRoles(Long targetId, AssignRolesRequest req) {
        require(targetId);
        List<String> codes = req.roleCodes().stream().distinct().toList();
        List<SysRole> roles = roleMapper.selectList(Wrappers.<SysRole>lambdaQuery().in(SysRole::getRoleCode, codes));
        if (roles.size() != new HashSet<>(codes).size()) {
            throw new BizException("角色不存在");
        }
        if (targetId.equals(currentId()) && roles.stream().noneMatch(r -> ROLE_ADMIN.equals(r.getRoleCode()))) {
            throw new BizException("不能取消自己的管理员角色");
        }
        userRoleMapper.delete(Wrappers.<SysUserRole>lambdaQuery().eq(SysUserRole::getUserId, targetId));
        for (SysRole role : roles) {
            SysUserRole link = new SysUserRole();
            link.setUserId(targetId);
            link.setRoleId(role.getId());
            userRoleMapper.insert(link);
        }
        sessionService.invalidateUserCache(targetId);
    }

    public List<SysRole> roles() {
        return roleMapper.selectList(Wrappers.<SysRole>lambdaQuery().orderByAsc(SysRole::getId));
    }

    private SysUser require(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "用户不存在");
        }
        return user;
    }

    private static Long currentId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : (Long) auth.getPrincipal();
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    public record LoginSession(LoginResponse response, String refreshCookieValue) {
    }
}
