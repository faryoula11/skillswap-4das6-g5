package com.skillswap.forumservice.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import com.skillswap.forumservice.exception.UnauthorizedException;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Donne le membre connecté, lu uniquement dans le JWT Keycloak validé par Spring Security :
 * identifiant = claim "sub", rôles = autorités ROLE_USER / ROLE_ADMIN.
 * Aucun en-tête X-User-Id n'est accepté (même règle que skill-service).
 */
@Component
public class CurrentUserProvider {

    public AuthenticatedUser require() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            String sub = jwtAuth.getToken().getSubject();
            if (sub != null && !sub.isBlank()) {
                Set<String> roles = jwtAuth.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .map(String::toUpperCase)
                        .map(a -> a.startsWith("ROLE_") ? a.substring(5) : a)
                        .collect(Collectors.toSet());
                return new AuthenticatedUser(sub.trim(), roles);
            }
        }
        throw new UnauthorizedException("Un jeton JWT Keycloak valide est requis.");
    }
}
