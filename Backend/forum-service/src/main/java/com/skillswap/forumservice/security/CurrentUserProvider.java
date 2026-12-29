package com.skillswap.forumservice.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import com.skillswap.forumservice.exception.UnauthorizedException;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Donne le membre connecté, lu uniquement dans le JWT Keycloak validé par Spring Security :
 * identifiant = claim "sub", nom = claim "name" (sinon "preferred_username"),
 * rôles = autorités ROLE_USER / ROLE_ADMIN.
 * Aucun en-tête X-User-Id n'est accepté (même règle que skill-service).
 */
@Component
public class CurrentUserProvider {

    /** Le membre connecté, ou 401 s'il n'y a pas de JWT valide. */
    public AuthenticatedUser require() {
        return optional().orElseThrow(() -> new UnauthorizedException("Un jeton JWT Keycloak valide est requis."));
    }

    /** Le membre connecté s'il y en a un (pages publiques qui affichent plus d'informations aux membres). */
    public Optional<AuthenticatedUser> optional() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            Jwt jwt = jwtAuth.getToken();
            String sub = jwt.getSubject();
            if (sub != null && !sub.isBlank()) {
                Set<String> roles = jwtAuth.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .map(String::toUpperCase)
                        .map(a -> a.startsWith("ROLE_") ? a.substring(5) : a)
                        .collect(Collectors.toSet());
                return Optional.of(new AuthenticatedUser(sub.trim(), displayName(jwt, sub.trim()), roles));
            }
        }
        return Optional.empty();
    }

    private static String displayName(Jwt jwt, String fallback) {
        for (String claim : new String[]{"name", "preferred_username"}) {
            String value = jwt.getClaimAsString(claim);
            if (value != null && !value.isBlank()) {
                return value.trim().length() > 120 ? value.trim().substring(0, 120) : value.trim();
            }
        }
        return fallback;
    }
}
