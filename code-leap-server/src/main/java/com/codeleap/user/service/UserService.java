package com.codeleap.user.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.codeleap.common.BizException;
import com.codeleap.common.FlexUpdates;
import com.codeleap.common.PageResult;
import com.codeleap.security.JwtService;
import com.codeleap.security.AuthCacheService;
import com.codeleap.user.dto.AssignRolesRequest;
import com.codeleap.user.dto.ChangeEmailRequest;
import com.codeleap.user.dto.ChangePasswordRequest;
import com.codeleap.user.dto.EmailChangeTicketVO;
import com.codeleap.user.dto.EmailCodePurpose;
import com.codeleap.user.dto.EmailCodeRequest;
import com.codeleap.user.dto.LoginRequest;
import com.codeleap.user.dto.LoginResponse;
import com.codeleap.user.dto.RegisterRequest;
import com.codeleap.user.dto.ResetPasswordRequest;
import com.codeleap.user.dto.UpdateProfileRequest;
import com.codeleap.user.dto.UserVO;
import com.codeleap.user.dto.VerifyEmailChangeRequest;
import com.codeleap.user.entity.SysRole;
import com.codeleap.user.entity.SysUser;
import com.codeleap.user.entity.SysUserRole;
import com.codeleap.user.mapper.SysRoleMapper;
import com.codeleap.user.mapper.SysUserMapper;
import com.codeleap.user.mapper.SysUserRoleMapper;
import com.codeleap.user.mapper.UserRoleCodeRow;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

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
    private final AvatarStorageService avatarStorage;
    private final EmailVerificationService emailVerification;
    private final UserDeletionService userDeletion;
    private final String dummyPasswordHash;

    public UserService(SysUserMapper userMapper, SysRoleMapper roleMapper, SysUserRoleMapper userRoleMapper,
                       PasswordEncoder passwordEncoder, JwtService jwtService,
                       LoginRateLimiter loginRateLimiter, UserSessionService sessionService,
                       AuthCacheService authCache, AvatarStorageService avatarStorage,
                       EmailVerificationService emailVerification,
                       UserDeletionService userDeletion) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginRateLimiter = loginRateLimiter;
        this.sessionService = sessionService;
        this.authCache = authCache;
        this.avatarStorage = avatarStorage;
        this.emailVerification = emailVerification;
        this.userDeletion = userDeletion;
        // 用户不存在时也执行一次 BCrypt，避免通过响应耗时判断账号是否存在。
        this.dummyPasswordHash = passwordEncoder.encode("codeleap-login-timing-placeholder");
    }

    @Transactional
    public UserVO register(RegisterRequest req) {
        String username = req.username().trim();
        String email = emailVerification.normalizeEmail(req.email());
        if (userMapper.selectCountByQuery(QueryWrapper.create().eq(SysUser::getUsername, username)) > 0) {
            throw new BizException("用户名已存在");
        }
        if (findByEmail(email) != null) {
            throw new BizException("该邮箱已注册");
        }
        emailVerification.verifyAndConsume(email, EmailCodePurpose.REGISTER, req.code());
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(req.password()));
        user.setNickname(StringUtils.hasText(req.nickname()) ? req.nickname().trim() : username);
        user.setEmail(email);
        user.setGender(0);
        user.setStatus(0);
        try {
            userMapper.insertSelective(user);
        } catch (DuplicateKeyException e) {
            // 并发注册同一用户名，或邮箱被占用
            throw new BizException("用户名或邮箱已被占用");
        }
        SysRole role = roleMapper.selectOneByQuery(QueryWrapper.create().eq(SysRole::getRoleCode, ROLE_USER));
        SysUserRole link = new SysUserRole();
        link.setUserId(user.getId());
        link.setRoleId(role.getId());
        userRoleMapper.insertSelective(link);
        return UserVO.of(userMapper.selectOneById(user.getId()), List.of(ROLE_USER));
    }

    public void sendEmailCode(EmailCodeRequest req, Long authenticatedUserId) {
        String email = emailVerification.normalizeEmail(req.email());
        if (req.purpose() == EmailCodePurpose.CHANGE_EMAIL) {
            if (authenticatedUserId == null) {
                throw new BizException(HttpStatus.UNAUTHORIZED, "请先登录");
            }
            SysUser current = require(authenticatedUserId);
            if (!StringUtils.hasText(current.getEmail())) {
                throw new BizException("当前账号未绑定邮箱，无法更换邮箱");
            }
            String currentEmail = emailVerification.normalizeEmail(current.getEmail());
            if (StringUtils.hasText(req.changeToken())) {
                emailVerification.requireEmailChangeTicket(req.changeToken(), authenticatedUserId, currentEmail);
                if (email.equals(currentEmail)) {
                    throw new BizException("新邮箱不能与当前邮箱相同");
                }
                if (findByEmail(email) != null) {
                    throw new BizException("该邮箱已注册");
                }
            } else if (!email.equals(currentEmail)) {
                throw new BizException("请先验证原邮箱");
            }
            emailVerification.sendCode(email, req.purpose());
            return;
        }
        if (req.purpose() == EmailCodePurpose.CHANGE_PASSWORD) {
            if (authenticatedUserId == null) {
                throw new BizException(HttpStatus.UNAUTHORIZED, "请先登录");
            }
            SysUser current = require(authenticatedUserId);
            if (!StringUtils.hasText(current.getEmail())) {
                throw new BizException("当前账号未绑定邮箱，无法修改密码");
            }
            if (!email.equals(emailVerification.normalizeEmail(current.getEmail()))) {
                throw new BizException("验证码邮箱必须与当前账号绑定邮箱一致");
            }
            if (!StringUtils.hasText(req.oldPassword())
                || !passwordEncoder.matches(req.oldPassword(), current.getPassword())) {
                throw new BizException("原密码不正确");
            }
            emailVerification.sendCode(email, req.purpose());
            return;
        }
        SysUser user = findByEmail(email);
        if (req.purpose() == EmailCodePurpose.REGISTER) {
            if (user != null) {
                throw new BizException("该邮箱已注册");
            }
        } else if (user == null || !user.isEnabled()) {
            // 登录和重置密码不暴露邮箱是否存在；不存在或已禁用时不发送邮件。
            return;
        }
        emailVerification.sendCode(email, req.purpose());
    }

    public EmailChangeTicketVO verifyEmailChange(VerifyEmailChangeRequest req) {
        Long id = currentId();
        SysUser user = require(id);
        if (!StringUtils.hasText(user.getEmail())) {
            throw new BizException("当前账号未绑定邮箱，无法更换邮箱");
        }
        String currentEmail = emailVerification.normalizeEmail(user.getEmail());
        emailVerification.verifyAndConsume(currentEmail, EmailCodePurpose.CHANGE_EMAIL, req.code());
        return new EmailChangeTicketVO(emailVerification.issueEmailChangeTicket(id, currentEmail));
    }

    @Transactional
    public UserVO changeEmail(ChangeEmailRequest req) {
        Long id = currentId();
        SysUser user = require(id);
        if (!StringUtils.hasText(user.getEmail())) {
            throw new BizException("当前账号未绑定邮箱，无法更换邮箱");
        }
        String currentEmail = emailVerification.normalizeEmail(user.getEmail());
        String newEmail = emailVerification.normalizeEmail(req.newEmail());
        emailVerification.requireEmailChangeTicket(req.ticket(), id, currentEmail);
        if (newEmail.equals(currentEmail)) {
            throw new BizException("新邮箱不能与当前邮箱相同");
        }
        if (findByEmail(newEmail) != null) {
            throw new BizException("该邮箱已注册");
        }
        emailVerification.verifyAndConsume(newEmail, EmailCodePurpose.CHANGE_EMAIL, req.code());
        SysUser update = FlexUpdates.entity(SysUser.class,
            changes -> changes.set(SysUser::getEmail, newEmail, true));
        try {
            int updated = userMapper.updateByQuery(update, true, QueryWrapper.create()
                .eq(SysUser::getId, id)
                .eq(SysUser::getEmail, currentEmail));
            if (updated != 1) {
                throw new BizException("当前邮箱已发生变化，请重新验证原邮箱");
            }
        } catch (DuplicateKeyException e) {
            throw new BizException("该邮箱已注册");
        }
        emailVerification.consumeEmailChangeTicket(req.ticket());
        return UserVO.of(require(id), userRoleMapper.selectRoleCodes(id));
    }

    public LoginSession login(LoginRequest req, String clientIp, String userAgent) {
        boolean emailCodeLogin = StringUtils.hasText(req.email()) || StringUtils.hasText(req.code());
        SysUser user;
        String limiterIdentity;
        if (emailCodeLogin) {
            if (!StringUtils.hasText(req.email()) || !StringUtils.hasText(req.code())) {
                throw new BizException("请输入邮箱和验证码");
            }
            String email = emailVerification.normalizeEmail(req.email());
            limiterIdentity = email;
            loginRateLimiter.assertAllowed(limiterIdentity, clientIp);
            try {
                emailVerification.verifyAndConsume(email, EmailCodePurpose.LOGIN, req.code());
            } catch (BizException e) {
                loginRateLimiter.recordFailure(limiterIdentity, clientIp);
                throw new BizException(HttpStatus.UNAUTHORIZED, "邮箱或验证码错误");
            }
            user = findByEmail(email);
            if (user == null) {
                loginRateLimiter.recordFailure(limiterIdentity, clientIp);
                throw new BizException(HttpStatus.UNAUTHORIZED, "邮箱或验证码错误");
            }
        } else {
            if (!StringUtils.hasText(req.username()) || !StringUtils.hasText(req.password())) {
                throw new BizException("请输入用户名和密码，或使用邮箱验证码登录");
            }
            String account = req.username().trim();
            limiterIdentity = account.toLowerCase(Locale.ROOT);
            loginRateLimiter.assertAllowed(limiterIdentity, clientIp);
            user = findLoginAccount(account);
            String storedHash = user == null ? dummyPasswordHash : user.getPassword();
            boolean passwordMatches = passwordEncoder.matches(req.password(), storedHash);
            // 用户不存在和密码错误给同一句，避免枚举账号
            if (user == null || !passwordMatches) {
                loginRateLimiter.recordFailure(limiterIdentity, clientIp);
                throw new BizException(HttpStatus.UNAUTHORIZED, "账号或密码错误");
            }
        }
        if (!user.isEnabled()) {
            throw new BizException(HttpStatus.FORBIDDEN, "账号已被禁用");
        }
        loginRateLimiter.reset(limiterIdentity, clientIp);
        return createLoginSession(user, clientIp, userAgent);
    }

    /** 通过邮箱验证码重置密码，并撤销该账号的全部登录会话。 */
    @Transactional
    public void resetPassword(ResetPasswordRequest req) {
        String email = emailVerification.normalizeEmail(req.email());
        emailVerification.verifyAndConsume(email, EmailCodePurpose.RESET_PASSWORD, req.code());
        SysUser user = findByEmail(email);
        if (user == null) {
            throw new BizException(HttpStatus.BAD_REQUEST, "验证码无效或已过期");
        }
        if (!user.isEnabled()) {
            throw new BizException(HttpStatus.FORBIDDEN, "账号已被禁用");
        }
        if (passwordEncoder.matches(req.newPassword(), user.getPassword())) {
            throw new BizException("新密码不能与原密码相同");
        }
        SysUser update = FlexUpdates.entity(SysUser.class,
            changes -> changes.set(SysUser::getPassword, passwordEncoder.encode(req.newPassword()), true));
        userMapper.updateByQuery(update, true, QueryWrapper.create().eq(SysUser::getId, user.getId()));
        sessionService.revokeAllForUser(user.getId());
    }

    private LoginSession createLoginSession(SysUser user, String clientIp, String userAgent) {
        LocalDateTime now = LocalDateTime.now();
        SysUser loginUpdate = FlexUpdates.entity(SysUser.class,
            changes -> changes.set(SysUser::getLastLoginTime, now, true));
        userMapper.updateByQuery(loginUpdate, true, QueryWrapper.create().eq(SysUser::getId, user.getId()));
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

    /** PUT 语义：请求里这些资料字段整体替换，不传等于清空。 */
    public UserVO updateProfile(UpdateProfileRequest req) {
        Long id = currentId();
        try {
            SysUser update = FlexUpdates.entity(SysUser.class, changes -> changes
                .set(SysUser::getNickname, blankToNull(req.nickname()), true)
                .set(SysUser::getSignature, blankToNull(req.signature()), true)
                .set(SysUser::getLocation, blankToNull(req.location()), true)
                .set(SysUser::getBirthday, req.birthday(), true)
                .set(SysUser::getWorkExperience, blankToNull(req.workExperience()), true)
                .set(SysUser::getEducationExperience, blankToNull(req.educationExperience()), true)
                .set(SysUser::getSkillTags, blankToNull(req.skillTags()), true)
                .set(SysUser::getGender, req.gender() == null ? 0 : req.gender(), true));
            userMapper.updateByQuery(update, true, QueryWrapper.create().eq(SysUser::getId, id));
        } catch (DuplicateKeyException e) {
            throw new BizException("邮箱已被占用");
        }
        return UserVO.of(require(id), userRoleMapper.selectRoleCodes(id));
    }

    public UserVO updateAvatar(MultipartFile file) {
        Long id = currentId();
        SysUser user = require(id);
        String oldAvatar = user.getAvatar();
        AvatarStorageService.StoredAvatar stored = avatarStorage.store(id, file);
        try {
            SysUser update = FlexUpdates.entity(SysUser.class,
                changes -> changes.set(SysUser::getAvatar, stored.url(), true));
            int updated = userMapper.updateByQuery(update, true, QueryWrapper.create().eq(SysUser::getId, id));
            if (updated != 1) {
                throw new BizException(HttpStatus.NOT_FOUND, "用户不存在");
            }
        } catch (RuntimeException e) {
            avatarStorage.deleteObject(stored.objectKey());
            throw e;
        }
        avatarStorage.deleteByUrl(oldAvatar);
        return UserVO.of(require(id), userRoleMapper.selectRoleCodes(id));
    }

    public UserVO removeAvatar() {
        Long id = currentId();
        SysUser user = require(id);
        SysUser update = FlexUpdates.entity(SysUser.class,
            changes -> changes.set(SysUser::getAvatar, null, true));
        userMapper.updateByQuery(update, true, QueryWrapper.create().eq(SysUser::getId, id));
        avatarStorage.deleteByUrl(user.getAvatar());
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
        if (!StringUtils.hasText(user.getEmail())) {
            throw new BizException("当前账号未绑定邮箱，无法修改密码");
        }
        emailVerification.verifyAndConsume(
            user.getEmail(), EmailCodePurpose.CHANGE_PASSWORD, req.code());
        SysUser update = FlexUpdates.entity(SysUser.class,
            changes -> changes.set(SysUser::getPassword, passwordEncoder.encode(req.newPassword()), true));
        userMapper.updateByQuery(update, true, QueryWrapper.create().eq(SysUser::getId, id));
        sessionService.revokeAllForUser(id);
    }

    public PageResult<UserVO> pageUsers(int pageNum, int pageSize, String keyword) {
        int size = Math.min(Math.max(pageSize, 1), 100);
        QueryWrapper query = QueryWrapper.create();
        if (StringUtils.hasText(keyword)) {
            String pattern = "%" + keyword.trim() + "%";
            query.and("username LIKE ? OR nickname LIKE ?", pattern, pattern);
        }
        query.orderBy(SysUser::getId, false);
        Page<SysUser> page = userMapper.paginate(Math.max(pageNum, 1), size, query);
        List<Long> ids = page.getRecords().stream().map(SysUser::getId).toList();
        Map<Long, List<String>> rolesByUser = new HashMap<>();
        if (!ids.isEmpty()) {
            for (UserRoleCodeRow row : userRoleMapper.selectRolesByUserIds(ids)) {
                rolesByUser.computeIfAbsent(row.getUserId(), ignored -> new ArrayList<>()).add(row.getRoleCode());
            }
        }
        return PageResult.of(page, u -> UserVO.of(u, rolesByUser.getOrDefault(u.getId(), List.of())));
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
        if (userRoleMapper.selectRoleCodes(targetId).contains(ROLE_ADMIN)) {
            throw new BizException("不能修改管理员账号状态");
        }
        SysUser update = FlexUpdates.entity(SysUser.class,
            changes -> changes.set(SysUser::getStatus, status, true));
        userMapper.updateByQuery(update, true, QueryWrapper.create().eq(SysUser::getId, targetId));
        if (status == 1) {
            sessionService.revokeAllForUser(targetId);
        }
    }

    @Transactional
    public void assignRoles(Long targetId, AssignRolesRequest req) {
        require(targetId);
        List<String> codes = req.roleCodes().stream().distinct().toList();
        List<SysRole> roles = roleMapper.selectListByQuery(QueryWrapper.create().in(SysRole::getRoleCode, codes));
        if (roles.size() != new HashSet<>(codes).size()) {
            throw new BizException("角色不存在");
        }
        if (targetId.equals(currentId()) && roles.stream().noneMatch(r -> ROLE_ADMIN.equals(r.getRoleCode()))) {
            throw new BizException("不能取消自己的管理员角色");
        }
        if (!targetId.equals(currentId()) && codes.contains(ROLE_ADMIN)) {
            throw new BizException("不能给其他用户分配管理员角色");
        }
        userRoleMapper.deleteByQuery(QueryWrapper.create().eq(SysUserRole::getUserId, targetId));
        for (SysRole role : roles) {
            SysUserRole link = new SysUserRole();
            link.setUserId(targetId);
            link.setRoleId(role.getId());
            userRoleMapper.insertSelective(link);
        }
        sessionService.invalidateUserCache(targetId);
    }

    public List<SysRole> roles() {
        return roleMapper.selectListByQuery(QueryWrapper.create().orderBy(SysRole::getId, true));
    }

    public void deleteUser(Long targetId) {
        userDeletion.delete(targetId, currentId());
    }

    private SysUser findLoginAccount(String account) {
        SysUser user = userMapper.selectOneByQuery(QueryWrapper.create().eq(SysUser::getUsername, account));
        if (user != null || !account.contains("@")) {
            return user;
        }
        try {
            return findByEmail(emailVerification.normalizeEmail(account));
        } catch (BizException ignored) {
            return null;
        }
    }

    private SysUser findByEmail(String email) {
        return userMapper.selectOneByQuery(QueryWrapper.create().eq(SysUser::getEmail, email));
    }

    private SysUser require(Long id) {
        SysUser user = userMapper.selectOneById(id);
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
