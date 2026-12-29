
package tn.esprit.exchangeservice.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.OAuthFlow;
import io.swagger.v3.oas.annotations.security.OAuthFlows;
import io.swagger.v3.oas.annotations.security.OAuthScope;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;

import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "SkillSwap - Exchange Service API",
                version = "1.0",
                description = "API de gestion des échanges et des formations"
        ),
        security = {
                @SecurityRequirement(name = "keycloak"),
                @SecurityRequirement(name = "bearerAuth")
        }
)
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP,
        scheme = "bearer", bearerFormat = "JWT",
        description = "Coller le jeton d’accès Keycloak sans le préfixe Bearer.")
@SecurityScheme(
        name = "keycloak",
        type = SecuritySchemeType.OAUTH2,
        flows = @OAuthFlows(
                authorizationCode = @OAuthFlow(
                        authorizationUrl =
                                "http://localhost:8180/realms/skillswap/protocol/openid-connect/auth",
                        tokenUrl =
                                "http://localhost:8180/realms/skillswap/protocol/openid-connect/token",
                        scopes = {
                                @OAuthScope(
                                        name = "openid",
                                        description = "Authentification OpenID Connect"
                                )
                        }
                )
        )
)


public class OpenApiConfig {

    @Bean
    public OpenAPI exchangeOpenAPI() {
        return new OpenAPI()
                .addServersItem(new Server()
                        .url("http://localhost:8090")
                        .description("API Gateway"))
                .addServersItem(new Server()
                        .url("http://localhost:8083")
                        .description("Exchange Service direct"));
    }
}
