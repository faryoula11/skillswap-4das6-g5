package tn.esprit.skillswap.gateway;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * Transmet l'identite du JWT a learning-service sous forme d'en-tetes (voir Auth.java du service) :
 *   X-User-Id    = claim sub (identifiant Keycloak)
 *   X-User-Roles = realm_access.roles, separes par des virgules
 * Les en-tetes envoyes par le client sont toujours retires : seul le token valide decide de l'identite.
 */
@Component
public class UserHeadersFilter implements GlobalFilter, Ordered {

    static final String USER_ID = "X-User-Id";
    static final String USER_ROLES = "X-User-Roles";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(JwtAuthenticationToken.class::isInstance)
                .map(auth -> withUserHeaders(exchange, ((JwtAuthenticationToken) auth).getToken()))
                .switchIfEmpty(Mono.fromSupplier(() -> withoutUserHeaders(exchange)))
                .flatMap(chain::filter);
    }

    private ServerWebExchange withUserHeaders(ServerWebExchange exchange, Jwt jwt) {
        HttpHeaders headers = copyWithoutUserHeaders(exchange.getRequest().getHeaders());
        headers.set(USER_ID, jwt.getSubject());
        headers.set(USER_ROLES, String.join(",", realmRoles(jwt)));
        return withHeaders(exchange, headers);
    }

    private ServerWebExchange withoutUserHeaders(ServerWebExchange exchange) {
        return withHeaders(exchange, copyWithoutUserHeaders(exchange.getRequest().getHeaders()));
    }

    private static HttpHeaders copyWithoutUserHeaders(HttpHeaders original) {
        // Les en-tetes de la requete recue sont en lecture seule : on travaille sur une copie
        HttpHeaders copy = new HttpHeaders();
        copy.addAll(original);
        copy.remove(USER_ID);
        copy.remove(USER_ROLES);
        return copy;
    }

    private static ServerWebExchange withHeaders(ServerWebExchange exchange, HttpHeaders headers) {
        ServerHttpRequest request = new ServerHttpRequestDecorator(exchange.getRequest()) {
            @Override
            public HttpHeaders getHeaders() {
                return headers;
            }
        };
        return exchange.mutate().request(request).build();
    }

    static List<String> realmRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return roles.stream().map(String::valueOf).toList();
    }

    @Override
    public int getOrder() {
        // Avant le routage (LoadBalancerClientFilter = 10150), apres la securite (filtre WebFlux, deja passe)
        return 0;
    }
}
