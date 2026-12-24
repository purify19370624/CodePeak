package com.codeleap.user.controller;

import java.time.Duration;

import com.codeleap.common.ApiResponse;
import com.codeleap.user.dto.ChangeEmailRequest;
import com.codeleap.user.dto.ChangePasswordRequest;
import com.codeleap.user.dto.EmailChangeTicketVO;
import com.codeleap.user.dto.EmailCodeRequest;
import com.codeleap.user.dto.LoginRequest;
import com.codeleap.user.dto.LoginResponse;
import com.codeleap.user.dto.RegisterRequest;
import com.codeleap.user.dto.ResetPasswordRequest;
import com.codeleap.user.dto.UpdateProfileRequest;
import com.codeleap.user.dto.UserVO;
import com.codeleap.user.dto.VerifyEmailChangeRequest;
import com.codeleap.user.service.UserService;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/user")
public class UserController {

    private static final String REFRESH_COOKIE = "codeleap_refresh";

    private final UserService userService;
    private final boolean cookieSecure;
    private final Duration refreshExpire;

    public UserController(UserService userService,
                          @Value("${auth.refresh.cookie-secure:false}") boolean cookieSecure,
                          @Value("${auth.refresh.expire:30d}") Duration refreshExpire) {
        this.userService = userService;
        this.cookieSecure = cookieSecure;
        this.refreshExpire = refreshExpire;
    }

    @PostMapping("/register")
    public ApiResponse<UserVO> register(@Valid @RequestBody RegisterRequest req) {
        return ApiResponse.ok(userService.register(req));
    }

    @PostMapping("/email/code")
    public ApiResponse<Void> sendEmailCode(@Valid @RequestBody EmailCodeRequest req,
                                           Authentication authentication) {
        Long userId = authentication != null && authentication.getPrincipal() instanceof Long id ? id : null;
        userService.sendEmailCode(req, userId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/email/change/verify")
    public ApiResponse<EmailChangeTicketVO> verifyEmailChange(
            @Valid @RequestBody VerifyEmailChangeRequest req) {
        return ApiResponse.ok(userService.verifyEmailChange(req));
    }

    @PutMapping("/email")
    public ApiResponse<UserVO> changeEmail(@Valid @RequestBody ChangeEmailRequest req) {
        return ApiResponse.ok(userService.changeEmail(req));
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest req, HttpServletRequest request,
                                            HttpServletResponse response) {
        UserService.LoginSession session = userService.login(req, clientIp(request), userAgent(request));
        writeRefreshCookie(response, session.refreshCookieValue());
        return ApiResponse.ok(session.response());
    }

    @PostMapping("/refresh")
    public ApiResponse<LoginResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshCookie,
            HttpServletRequest request, HttpServletResponse response) {
        UserService.LoginSession session = userService.refresh(refreshCookie, clientIp(request), userAgent(request));
        writeRefreshCookie(response, session.refreshCookieValue());
        return ApiResponse.ok(session.response());
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshCookie,
            HttpServletResponse response) {
        userService.logout(refreshCookie);
        clearRefreshCookie(response);
        return ApiResponse.ok(null);
    }

    @GetMapping("/me")
    public ApiResponse<UserVO> me() {
        return ApiResponse.ok(userService.current());
    }

    @PutMapping("/profile")
    public ApiResponse<UserVO> updateProfile(@Valid @RequestBody UpdateProfileRequest req) {
        return ApiResponse.ok(userService.updateProfile(req));
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<UserVO> uploadAvatar(@RequestPart("file") MultipartFile file) {
        return ApiResponse.ok(userService.updateAvatar(file));
    }

    @DeleteMapping("/avatar")
    public ApiResponse<UserVO> removeAvatar() {
        return ApiResponse.ok(userService.removeAvatar());
    }

    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        userService.changePassword(req);
        return ApiResponse.ok(null);
    }

    @PostMapping("/password/reset")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        userService.resetPassword(req);
        return ApiResponse.ok(null);
    }

    private static String clientIp(HttpServletRequest request) {
        // Nginx 会覆盖 X-Real-IP；本地直连时回退到 TCP 来源地址。
        String realIp = request.getHeader("X-Real-IP");
        return realIp == null || realIp.isBlank() ? request.getRemoteAddr() : realIp.trim();
    }

    private static String userAgent(HttpServletRequest request) {
        return request.getHeader("User-Agent");
    }

    private void writeRefreshCookie(HttpServletResponse response, String value) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, value)
            .httpOnly(true)
            .secure(cookieSecure)
            .sameSite("Lax")
            .path("/api/user")
            .maxAge(refreshExpire)
            .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, "")
            .httpOnly(true)
            .secure(cookieSecure)
            .sameSite("Lax")
            .path("/api/user")
            .maxAge(Duration.ZERO)
            .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
