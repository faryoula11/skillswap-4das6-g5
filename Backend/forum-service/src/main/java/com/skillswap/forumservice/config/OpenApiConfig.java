package com.skillswap.forumservice.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.OAuthFlow;
import io.swagger.v3.oas.annotations.security.OAuthFlows;
import io.swagger.v3.oas.annotations.security.OAuthScope;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Page Swagger du forum : http://localhost:8086/swagger-ui.html
 * (ou via la gateway : http://localhost:8090/swagger-ui.html -> "Forum Service").
 * Le bouton "Authorize" se connecte à Keycloak (realm skillswap, client skillswap-swagger, PKCE),
 * comme pour skill-service.
 */
@Configuration
@OpenAPIDefinition(security = @SecurityRequirement(name = "keycloak"))
@SecurityScheme(
        name = "keycloak",
        type = SecuritySchemeType.OAUTH2,
        flows = @OAuthFlows(
                authorizationCode = @OAuthFlow(
                        authorizationUrl = "http://localhost:8180/realms/skillswap/protocol/openid-connect/auth",
                        tokenUrl = "http://localhost:8180/realms/skillswap/protocol/openid-connect/token",
                        scopes = @OAuthScope(name = "openid", description = "Authentification OpenID Connect")
                )
        )
)
public class OpenApiConfig {

    @Bean
    OpenAPI forumOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("SkillSwap · forum-service")
                        .description("Forum de questions / réponses par compétence (MS6).")
                        .version("1.0"))
                .addServersItem(new Server().url("http://localhost:8090").description("API Gateway SkillSwap"))
                .addServersItem(new Server().url("http://localhost:8086").description("Forum Service direct"));
    }
}
