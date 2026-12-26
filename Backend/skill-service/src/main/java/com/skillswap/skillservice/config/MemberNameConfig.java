package com.skillswap.skillservice.config;

import com.skillswap.skillservice.service.MemberNameService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Retient le nom de chaque membre connecté qui utilise skill-service, après validation de son JWT. */
@Configuration
public class MemberNameConfig implements WebMvcConfigurer {

    private final MemberNameService memberNames;

    public MemberNameConfig(MemberNameService memberNames) {
        this.memberNames = memberNames;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken auth) {
                    memberNames.record(auth.getToken());
                }
                return true;
            }
        }).addPathPatterns("/api/**");
    }
}
