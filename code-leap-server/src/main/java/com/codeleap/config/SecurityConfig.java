package com.codeleap.config;

import java.io.IOException;

import com.codeleap.common.ApiResponse;
import com.codeleap.security.JwtAuthFilter;
import com.codeleap.security.JwtService;
import com.codeleap.user.mapper.SysUserMapper;
import com.codeleap.user.mapper.SysUserRoleMapper;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** 全站无状态 JWT：只有 health 和登录注册放行，/admin/** 要 ADMIN。 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String[] PUBLIC = {"/health", "/user/login", "/user/register", "/error"};

    private final ObjectMapper om;
    private final JwtService jwtService;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;

    public SecurityConfig(ObjectMapper om, JwtService jwtService, SysUserMapper userMapper,
                          SysUserRoleMapper userRoleMapper) {
        this.om = om;
        this.jwtService = jwtService;
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
            .formLogin(form -> form.disable())
            .httpBasic(basic -> basic.disable())
            .logout(logout -> logout.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(PUBLIC).permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> write(res, HttpStatus.UNAUTHORIZED, "未登录或登录已过期"))
                .accessDeniedHandler((req, res, ex) -> write(res, HttpStatus.FORBIDDEN, "无访问权限")))
            .addFilterBefore(new JwtAuthFilter(jwtService, userMapper, userRoleMapper),
                UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private void write(HttpServletResponse res, HttpStatus status, String message) throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        om.writeValue(res.getWriter(), ApiResponse.fail(status.value(), message));
    }
}
