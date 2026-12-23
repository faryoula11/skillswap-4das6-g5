package tn.esprit.reviewservice.common.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@Configuration
public class FeignConfig {

    // Transmet le token de l'utilisateur aux autres services
    @Bean
    public RequestInterceptor bearerInterceptor() {
        return template -> {
            if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken auth) {
                template.header("Authorization", "Bearer " + auth.getToken().getTokenValue());
            }
        };
    }
}