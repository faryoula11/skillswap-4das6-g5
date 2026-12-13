package com.skillswap.skillservice.security;

import com.skillswap.skillservice.exception.BadRequestException;
import com.skillswap.skillservice.exception.ForbiddenException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gestionnaire d'identité utilisateur pour le skill-service.
 *
 * Lit directement l'identifiant (claim "sub") et les rôles (ROLE_USER, ROLE_ADMIN)
 * depuis le jeton JWT Keycloak validé par Spring Security.
 */
@Component
public class SecurityContextHelper {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_ROLES = "X-User-Roles";

    public String getUserId(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuth) {
            Jwt jwt = jwtAuth.getToken();
            String sub = jwt.getSubject();
            if (sub != null && !sub.trim().isEmpty()) {
                return sub.trim();
            }
        } else if (authentication != null && authentication.isAuthenticated()
                && !"anonymousUser".equals(authentication.getName())) {
            return authentication.getName();
        }

        String headerUserId = request.getHeader(HEADER_USER_ID);
        if (headerUserId != null && !headerUserId.trim().isEmpty()) {
            return headerUserId.trim();
        }

        throw new BadRequestException("Identifiant utilisateur introuvable dans le jeton JWT Keycloak (claim 'sub').");
    }

    public Set<String> getRoles(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities() != null
                && !authentication.getAuthorities().isEmpty()) {
            return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(String::toUpperCase)
                .map(a -> a.startsWith("ROLE_") ? a.substring(5) : a)
                .collect(Collectors.toSet());
        }

        String rolesHeader = request.getHeader(HEADER_USER_ROLES);
        if (rolesHeader == null || rolesHeader.trim().isEmpty()) {
            return Collections.singleton("USER");
        }
        return Arrays.stream(rolesHeader.split(","))
            .map(String::trim)
            .map(String::toUpperCase)
            .collect(Collectors.toSet());
    }

    public boolean isAdmin(HttpServletRequest request) {
        return getRoles(request).contains("ADMIN");
    }

    public void requireAdmin(HttpServletRequest request) {
        if (!isAdmin(request)) {
            throw new ForbiddenException("Accès refusé : rôle ADMIN requis pour cette opération.");
        }
    }

    public void requireOwnerOrAdmin(HttpServletRequest request, String ownerUserId) {
        String currentUserId = getUserId(request);
        if (!currentUserId.equals(ownerUserId) && !isAdmin(request)) {
            throw new ForbiddenException("Accès refusé : vous n'êtes ni le propriétaire de cette ressource ni administrateur.");
        }
    }
}
