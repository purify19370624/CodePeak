package com.codeleap.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 默认全站需要登录；放行列表随登录接口落地后再补。 */
@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    private static final String[] PUBLIC = {
        "/health",
        "/user/login",
        "/user/register",
        "/error"
    };

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> StpUtil.checkLogin()))
            .addPathPatterns("/**")
            .excludePathPatterns(PUBLIC);
    }
}
