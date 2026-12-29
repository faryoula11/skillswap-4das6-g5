package com.skillswap.skillservice.security;

import com.skillswap.skillservice.exception.ForbiddenException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gestionnaire d'identité utilisateur pour le skill-service.
 *
 * Lit exclusivement l'identifiant (claim "sub") et les rôles (ROLE_USER, ROLE_ADMIN)
 * depuis le jeton JWT Keycloak validé par Spring Security (aucun fallback sur les en-têtes HTTP).
 */
@Component
public class SecurityContextHelper {

    public String getUserId(HttpServletRequest request) {
        String userId = getOptionalUserId(request);
        if (userId != null) {
            return userId;
        }
        throw new ForbiddenException("Identité Keycloak valide requise.");
    }

    public String getOptionalUserId(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuth) {
            String userId = jwtAuth.getToken().getSubject();
            if (userId != null && !userId.isBlank()) {
                return userId.trim();
            }
        }
        return null;
    }

    public Set<String> getRoles(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuth && jwtAuth.getAuthorities() != null) {
            return jwtAuth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(String::toUpperCase)
                .map(a -> a.startsWith("ROLE_") ? a.substring(5) : a)
                .collect(Collectors.toSet());
        }
        return Collections.emptySet();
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
