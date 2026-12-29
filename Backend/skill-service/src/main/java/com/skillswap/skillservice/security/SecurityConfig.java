package com.skillswap.skillservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillswap.skillservice.exception.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Configuration Spring Security + OAuth2 Resource Server (Keycloak JWT).
 * Conforme au Dossier Technique SkillSwap (Section 5) et à l'atelier Keycloak S8.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final ObjectMapper objectMapper;

    public SecurityConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Observabilité Actuator & Documentation Swagger
                .requestMatchers("/actuator/**", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()

                // Catalogue, Parcours de prérequis, Radar économique et Config Server welcome en lecture publique
                .requestMatchers(HttpMethod.GET, "/api/categories", "/api/categories/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/skills", "/api/skills/{id:[0-9]+}", "/api/skills/{id:[0-9]+}/path", "/api/skills/market-radar", "/api/skills/welcome").permitAll()

                // Administration du catalogue, doublons, offres inactives & statistiques : réservé au rôle ADMIN
                .requestMatchers(HttpMethod.GET, "/api/skills/stats", "/api/skills/duplicates", "/api/skills/stale-offers").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/categories/**", "/api/skills/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/categories/**", "/api/skills/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/categories/**", "/api/skills/**").hasRole("ADMIN")

                // Toutes les autres requêtes (/api/user-skills/**, etc.) nécessitent un token JWT valide
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                    ErrorResponse body = new ErrorResponse(
                        HttpStatus.UNAUTHORIZED.value(),
                        "Non authentifié",
                        "Un jeton JWT Keycloak valide (Bearer Token) est requis pour accéder à cette ressource.",
                        request.getRequestURI()
                    );
                    objectMapper.writeValue(response.getOutputStream(), body);
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(HttpStatus.FORBIDDEN.value());
                    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                    ErrorResponse body = new ErrorResponse(
                        HttpStatus.FORBIDDEN.value(),
                        "Accès interdit",
                        "Accès refusé : rôle ADMIN requis pour cette opération.",
                        request.getRequestURI()
                    );
                    objectMapper.writeValue(response.getOutputStream(), body);
                })
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
            );

        return http.build();
    }

    /**
     * Extrait les rôles Keycloak depuis realm_access.roles ET resource_access.<client>.roles
     * puis les normalise en ROLE_USER / ROLE_ADMIN (compatibilité majuscules/minuscules).
     */
    @Bean
    public Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(this::extractKeycloakRoles);
        return converter;
    }

    @SuppressWarnings("unchecked")
    private Collection<GrantedAuthority> extractKeycloakRoles(Jwt jwt) {
        Set<String> roles = new HashSet<>();

        // 1. Rôles globaux du realm (realm_access.roles)
        Map<String, Object> realmAccess = jwt.getClaim("realm_access");
        if (realmAccess != null && realmAccess.get("roles") instanceof Collection<?> realmRoles) {
            for (Object role : realmRoles) {
                if (role != null) {
                    roles.add(role.toString());
                }
            }
        }

        // 2. Rôles spécifiques au client (resource_access.<client>.roles — atelier Keycloak)
        Map<String, Object> resourceAccess = jwt.getClaim("resource_access");
        if (resourceAccess != null) {
            for (Object clientEntry : resourceAccess.values()) {
                if (clientEntry instanceof Map<?, ?> clientMap
                        && clientMap.get("roles") instanceof Collection<?> clientRoles) {
                    for (Object role : clientRoles) {
                        if (role != null) {
                            roles.add(role.toString());
                        }
                    }
                }
            }
        }

        return roles.stream()
            .map(String::trim)
            .filter(r -> !r.isEmpty())
            .map(String::toUpperCase)
            .map(r -> r.startsWith("ROLE_") ? r : "ROLE_" + r)
            .map(SimpleGrantedAuthority::new)
            .collect(Collectors.toSet());
    }
}
