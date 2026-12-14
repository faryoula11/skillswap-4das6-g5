package com.skillswap.forumservice.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Titre de la page Swagger : http://localhost:8086/swagger-ui.html */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI forumOpenApi() {
        return new OpenAPI().info(new Info()
                .title("SkillSwap · forum-service")
                .description("Forum de questions / réponses par compétence (MS6).")
                .version("1.0"));
    }
}
