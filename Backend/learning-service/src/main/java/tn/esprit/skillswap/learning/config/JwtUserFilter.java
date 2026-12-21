package tn.esprit.skillswap.learning.config;

import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tn.esprit.skillswap.learning.util.Auth;

/**
 * Identite de l'appelant a partir du JWT Keycloak, sans dependre de la Gateway utilisee
 * (ApiGatewayE transmet seulement Authorization, elle n'ajoute pas X-User-Id / X-User-Roles).
 * Avec un token, les en-tetes X-User-* recus sont toujours remplaces : le client ne peut pas les falsifier.
 */
@Component
public class JwtUserFilter extends OncePerRequestFilter {

    private static final String BEARER = "Bearer ";

    private final JwtDecoder decoder;
    private final ObjectMapper json;

    public JwtUserFilter(JwtDecoder decoder, ObjectMapper json) {
        this.decoder = decoder;
        this.json = json;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            chain.doFilter(request, response);
            return;
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(authorization.substring(BEARER.length()).trim());
        } catch (BadJwtException e) {
            reject(response, HttpStatus.UNAUTHORIZED, "Non authentifie", "Token Keycloak invalide ou expire.");
            return;
        } catch (JwtException e) {
            logger.warn("Verification du JWT impossible : " + e.getMessage());
            reject(response, HttpStatus.SERVICE_UNAVAILABLE, "Service indisponible", "Keycloak est injoignable.");
            return;
        }
        chain.doFilter(new UserRequest(request, jwt.getSubject(), String.join(",", realmRoles(jwt))), response);
    }

    private static List<String> realmRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return roles.stream().map(String::valueOf).toList();
    }

    private void reject(HttpServletResponse response, HttpStatus status, String title, String detail) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }

    /** Requete dont les en-tetes X-User-* viennent du token. */
    private static final class UserRequest extends HttpServletRequestWrapper {

        private final Map<String, String> identity = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

        UserRequest(HttpServletRequest request, String userId, String roles) {
            super(request);
            identity.put(Auth.USER_ID, userId);
            identity.put(Auth.USER_ROLES, roles);
        }

        @Override
        public String getHeader(String name) {
            return identity.containsKey(name) ? identity.get(name) : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            return identity.containsKey(name)
                    ? Collections.enumeration(List.of(identity.get(name)))
                    : super.getHeaders(name);
        }
    }
}
