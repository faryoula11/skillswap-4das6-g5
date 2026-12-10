package com.skillswap.skillservice.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String SECURITY_SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
            .info(new Info()
                .title("SkillSwap - Skill Service API")
                .version("1.0.0")
                .description("Microservice souverain de gestion du catalogue et des compétences des membres.\n\n" +
                             "**Authentification OAuth2 / JWT Keycloak :**\n" +
                             "Cliquez sur **Authorize** et collez le jeton d'accès JWT obtenu auprès de Keycloak " +
                             "(realm `skillswap`). Le catalogue (`GET /api/categories`, `GET /api/skills`) reste public.")
                .contact(new Contact()
                    .name("Amal Jemli")
                    .email("Amal.Jemli@esprit.tn")))
            .components(new Components()
                .addSecuritySchemes(SECURITY_SCHEME_NAME, new SecurityScheme()
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("bearer")
                    .bearerFormat("JWT")
                    .description("Access Token JWT émis par Keycloak (realm skillswap)")))
            .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
    }
}
