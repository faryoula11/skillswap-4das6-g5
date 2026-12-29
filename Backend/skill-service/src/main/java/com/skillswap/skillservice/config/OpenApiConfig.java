package com.skillswap.skillservice.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.OAuthFlow;
import io.swagger.v3.oas.annotations.security.OAuthFlows;
import io.swagger.v3.oas.annotations.security.OAuthScope;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
    info = @Info(
        title = "SkillSwap - Skill Service API",
        version = "1.0.0",
        description = "Microservice souverain de gestion du catalogue et des compétences des membres.",
        contact = @Contact(
            name = "Amal Jemli",
            email = "Amal.Jemli@esprit.tn"
        )
    ),
    security = {
        @SecurityRequirement(name = "bearerAuth"),
        @SecurityRequirement(name = "keycloak")
    }
)
@SecurityScheme(
    name = "bearerAuth",
    type = SecuritySchemeType.HTTP,
    scheme = "bearer",
    bearerFormat = "JWT",
    description = "Jeton JWT Keycloak (coller le token Bearer obtenu depuis Keycloak)"
)
@SecurityScheme(
    name = "keycloak",
    type = SecuritySchemeType.OAUTH2,
    flows = @OAuthFlows(
        authorizationCode = @OAuthFlow(
            authorizationUrl = "http://localhost:8180/realms/skillswap/protocol/openid-connect/auth",
            tokenUrl = "http://localhost:8180/realms/skillswap/protocol/openid-connect/token",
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
    public OpenAPI skillOpenAPI() {
        return new OpenAPI()
            .addServersItem(new Server()
                .url("http://localhost:8090")
                .description("API Gateway SkillSwap"))
            .addServersItem(new Server()
                .url("http://localhost:8082")
                .description("Skill Service direct"));
    }
}
