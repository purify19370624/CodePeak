package com.codeleap.security;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

import com.codeleap.user.entity.SysUser;
import com.codeleap.user.mapper.SysUserMapper;
import com.codeleap.user.mapper.SysUserRoleMapper;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 解析 Authorization: Bearer，每请求查一次用户与角色，保证禁用/改角色立即生效。
 * 不是 Spring bean：注册成 bean 会被 Servlet 容器再挂一次，每个请求多跑两遍查询。
 */
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String PREFIX = "Bearer ";

    private final JwtService jwt;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;

    public JwtAuthFilter(JwtService jwt, SysUserMapper userMapper, SysUserRoleMapper userRoleMapper) {
        this.jwt = jwt;
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(PREFIX)) {
            try {
                authenticate(jwt.parse(header.substring(PREFIX.length())));
            } catch (RuntimeException ignored) {
                // 无效/过期 token 当匿名，交给 entry point 返回 401
            }
        }
        chain.doFilter(request, response);
    }

    private void authenticate(Claims claims) {
        SysUser user = userMapper.selectById(Long.valueOf(claims.getSubject()));
        if (user == null || !user.isEnabled()
            || !Objects.equals(claims.get("pv", Integer.class), user.getPassword().hashCode())) {
            return;
        }
        List<SimpleGrantedAuthority> authorities = userRoleMapper.selectRoleCodes(user.getId()).stream()
            .map(code -> new SimpleGrantedAuthority("ROLE_" + code))
            .toList();
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user.getId(), null, authorities));
    }
}
