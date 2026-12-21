package tn.esprit.skillswap.gateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

/**
 * La Gateway est un OAuth2 Resource Server : chaque requete doit porter un JWT Keycloak valide
 * (en-tete Authorization: Bearer ...), sinon elle repond 401 sans appeler learning-service.
 * L'adresse du realm vient de spring.security.oauth2.resourceserver.jwt.issuer-uri.
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity serverHttpSecurity) {
        return serverHttpSecurity
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(exchange -> exchange
                        .pathMatchers("/eureka/**", "/actuator/health", "/actuator/info").permitAll()
                        // Pages et description de Swagger : publiques. Les appels /api/** faits depuis Swagger
                        // portent le token obtenu avec le bouton Authorize.
                        .pathMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        // Verification publique d'un certificat par son code (entreprise, formateur...)
                        .pathMatchers(HttpMethod.GET, "/api/certificates/verify/**").permitAll()
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()))
                .build();
    }
}
