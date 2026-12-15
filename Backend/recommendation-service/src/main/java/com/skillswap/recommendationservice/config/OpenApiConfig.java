package com.skillswap.recommendationservice.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.Scopes;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    private static final String OAUTH2_SCHEME = "keycloak_oauth2";

    @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri:http://localhost:8180/realms/skillswap}")
    private String issuerUri;

    @Bean
    public OpenAPI recommendationServiceOpenAPI() {
        String authUrl = issuerUri + "/protocol/openid-connect/auth";
        String tokenUrl = issuerUri + "/protocol/openid-connect/token";

        return new OpenAPI()
            .info(new Info()
                .title("SkillSwap - Recommendation Service API (MS7)")
                .version("1.0.0")
                .description("Service commun de recommandations basé sur un graphe Neo4j (Spring Data Neo4j + Cypher) " +
                             "et alimenté en asynchrone via RabbitMQ (skillswap.events).")
                .contact(new Contact()
                    .name("Équipe SkillSwap 4DAS6-G5 (Coordination : Amal Jemli)")
                    .email("Amal.Jemli@esprit.tn")))
            .servers(List.of(
                new Server().url("http://localhost:8090").description("API Gateway SkillSwap"),
                new Server().url("http://localhost:8087").description("Accès direct Recommendation Service")
            ))
            .components(new Components()
                .addSecuritySchemes(OAUTH2_SCHEME, new SecurityScheme()
                    .type(SecurityScheme.Type.OAUTH2)
                    .description("Authentification Keycloak OAuth2 (PKCE - client skillswap-swagger)")
                    .flows(new OAuthFlows()
                        .authorizationCode(new OAuthFlow()
                            .authorizationUrl(authUrl)
                            .tokenUrl(tokenUrl)
                            .scopes(new Scopes().addString("openid", "OpenID Connect"))))))
            .addSecurityItem(new SecurityRequirement().addList(OAUTH2_SCHEME));
    }
}
