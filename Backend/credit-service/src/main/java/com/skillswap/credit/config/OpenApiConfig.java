package com.skillswap.credit.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.OAuthFlow;
import io.swagger.v3.oas.annotations.security.OAuthFlows;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

/**
 * Documentation OpenAPI du credit-service.
 * <p>
 * Elle est exposée par la Gateway sur /credit/v3/api-docs (Swagger UI centralisé :
 * http://localhost:8090/swagger-ui.html, entrée « Credit Service »).
 * Deux façons de s'authentifier dans Swagger :
 * <ul>
 *   <li>bearerAuth : coller un jeton JWT Keycloak (Authorization: Bearer &lt;jeton&gt;) ;</li>
 *   <li>keycloak : se connecter avec Keycloak (OAuth2 Authorization Code + PKCE).</li>
 * </ul>
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "SkillSwap Credit Service API",
                version = "2.0",
                description = "MS4 - Portefeuille de crédits-temps : solde, bonus de bienvenue, "
                        + "blocage (escrow) des crédits d'un échange, transfert à l'enseignant, "
                        + "remboursement, historique et administration.",
                contact = @Contact(name = "Molka Khlaifi - 4DAS6 G5")
        ),
        servers = {
                @Server(url = "http://localhost:8090", description = "API Gateway SkillSwap (recommandé)"),
                @Server(url = "http://localhost:8084", description = "Credit Service en direct (debug)")
        },
        security = {
                @SecurityRequirement(name = "bearerAuth"),
                @SecurityRequirement(name = "keycloak")
        }
)
@SecurityScheme(
        name = "bearerAuth",
        description = "Jeton JWT délivré par Keycloak (realm skillswap)",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        in = SecuritySchemeIn.HEADER
)
@SecurityScheme(
        name = "keycloak",
        description = "Connexion Keycloak (client skillswap-swagger, PKCE)",
        type = SecuritySchemeType.OAUTH2,
        flows = @OAuthFlows(
                authorizationCode = @OAuthFlow(
                        authorizationUrl = "http://localhost:8180/realms/skillswap/protocol/openid-connect/auth",
                        tokenUrl = "http://localhost:8180/realms/skillswap/protocol/openid-connect/token"
                )
        )
)
public class OpenApiConfig {
}
