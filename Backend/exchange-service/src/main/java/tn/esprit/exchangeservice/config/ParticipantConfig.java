package tn.esprit.exchangeservice.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tn.esprit.exchangeservice.Services.ParticipantService;

/** Retient le nom de chaque membre qui utilise les échanges, après validation de son JWT par Spring Security. */
@Configuration
public class ParticipantConfig implements WebMvcConfigurer {

    private final ParticipantService participantService;

    public ParticipantConfig(ParticipantService participantService) {
        this.participantService = participantService;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(
                    HttpServletRequest request,
                    HttpServletResponse response,
                    Object handler) {

                if (SecurityContextHolder.getContext().getAuthentication()
                        instanceof JwtAuthenticationToken authentication) {
                    participantService.record(authentication.getToken());
                }
                return true;
            }
        }).addPathPatterns("/api/exchanges/**", "/api/training-sessions/**");
    }
}
