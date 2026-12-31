package tn.esprit.apigatewaye.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class SecurityConfig {

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {

        CorsConfiguration cors = new CorsConfiguration();

        // Swagger Exchange, Credit, Skill, Learning, Forum et Recommendation
        cors.setAllowedOrigins(List.of(
                "http://localhost:4200",
                "http://localhost:8081",
                "http://localhost:8082",
                "http://localhost:8083",
                "http://localhost:8084",
                "http://localhost:8085",
                "http://localhost:8086",
                "http://localhost:8087",
                "http://localhost:8090"

        ));

        cors.setAllowedMethods(List.of(
                "GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"
        ));

        cors.setAllowedHeaders(List.of("*"));

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/**", cors);

        return source;
    }

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(
            ServerHttpSecurity http) {

        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)

                .cors(cors -> cors.configurationSource(
                        corsConfigurationSource()
                ))

                .authorizeExchange(exchanges -> exchanges

                        // Autoriser les requetes CORS
                        .pathMatchers(HttpMethod.OPTIONS, "/**")
                        .permitAll()

                        // Autoriser Swagger UI centralise
                        .pathMatchers(
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/webjars/**",
                                "/v3/api-docs",
                                "/v3/api-docs/**",
                                "/exchange/v3/api-docs",
                                "/credit/v3/api-docs",
                                "/skill/v3/api-docs",
                                "/learning/v3/api-docs",
                                "/forum/v3/api-docs",
                                "/recommendation/v3/api-docs",
                                "/review/v3/api-docs"
                        )
                        .permitAll()

                        .pathMatchers(HttpMethod.GET,
                                "/api/categories",
                                "/api/categories/**",
                                "/api/skills",
                                "/api/skills/{id:[0-9]+}",
                                "/api/skills/{id:[0-9]+}/path",
                                "/api/skills/market-radar"
                        )
                        .permitAll()

                        // Lecture publique des sujets du forum (Forum Service)
                        .pathMatchers(HttpMethod.GET,
                                "/api/forum/topics",
                                "/api/forum/topics/**",
                                "/api/forum/stats",
                                "/api/forum/rules"
                        )
                        .permitAll()

                        // Verification publique d'un certificat par son code (Learning Service)
                        .pathMatchers(HttpMethod.GET,
                                "/api/certificates/verify/{code}"
                        )
                        .permitAll()

                        // Proteger toutes les API metier par JWT
                        .anyExchange()
                        .authenticated()
                )

                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(jwt -> {})
                )

                .build();
    }
}