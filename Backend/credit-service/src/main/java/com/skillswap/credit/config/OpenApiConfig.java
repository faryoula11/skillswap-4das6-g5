
package com.skillswap.credit.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.security.OAuthFlow;
import io.swagger.v3.oas.annotations.security.OAuthFlows;
import io.swagger.v3.oas.annotations.servers.Server;


@OpenAPIDefinition(
        info = @Info(
                title = "SkillSwap Credit Service API",
                version = "1.0"
        ),
        security = @SecurityRequirement(name = "keycloak"),
        servers = {
                @Server(
                        url = "http://localhost:8090",
                        description = "API Gateway SkillSwap"
                ),
                @Server(
                        url = "http://localhost:8084",
                        description = "Credit Service direct"
                )
        }
)

@SecurityScheme(
        name = "keycloak",
        type = SecuritySchemeType.OAUTH2,
        in = SecuritySchemeIn.HEADER,
        flows = @OAuthFlows(
                authorizationCode = @OAuthFlow(
                        authorizationUrl =
                                "http://localhost:8180/realms/skillswap/protocol/openid-connect/auth",
                        tokenUrl =
                                "http://localhost:8180/realms/skillswap/protocol/openid-connect/token"
                )
        )
)

@Server(
        url = "http://localhost:8090",
        description = "API Gateway SkillSwap"
)

public class OpenApiConfig {
}
