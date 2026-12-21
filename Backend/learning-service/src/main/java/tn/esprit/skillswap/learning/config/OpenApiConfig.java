package tn.esprit.skillswap.learning.config;

import java.util.Set;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.Scopes;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tn.esprit.skillswap.learning.util.Auth;

/**
 * Swagger avec connexion Keycloak (bouton Authorize) : flux authorization code + PKCE (page Keycloak)
 * ou flux password (username / mot de passe saisis directement dans Swagger).
 * Ouvrir Swagger via la Gateway : http://localhost:8090/swagger-ui.html
 * La Gateway verifie le token et remplit X-User-Id / X-User-Roles a partir de lui.
 */
@Configuration
public class OpenApiConfig {

    static final String SCHEME = "keycloak";

    @Bean
    OpenAPI learningOpenApi(
            @Value("${learning.keycloak.realm-url:http://localhost:8180/realms/skillswap}") String realmUrl,
            @Value("${server.port:8081}") String port) {
        OAuthFlow authorizationCode = new OAuthFlow()
                .authorizationUrl(realmUrl + "/protocol/openid-connect/auth")
                .tokenUrl(realmUrl + "/protocol/openid-connect/token")
                .scopes(new Scopes().addString("openid", "Authentification OpenID Connect"));
        // Connexion directe username / mot de passe dans la fenetre Authorize (sans popup Keycloak)
        OAuthFlow password = new OAuthFlow()
                .tokenUrl(realmUrl + "/protocol/openid-connect/token")
                .scopes(new Scopes().addString("openid", "Authentification OpenID Connect"));

        return new OpenAPI()
                .info(new Info()
                        .title("SkillSwap - Learning Service API")
                        .version("0.0.1")
                        .description("Quiz, tentatives, scores, badges et progression"))
                .addServersItem(new Server().url("http://localhost:8090").description("API Gateway (token Keycloak)"))
                .addServersItem(new Server().url("http://localhost:" + port)
                        .description("learning-service direct (en-tetes X-User-Id / X-User-Roles a la main)"))
                .components(new Components().addSecuritySchemes(SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.OAUTH2)
                        .description("Connexion avec un compte du realm skillswap (learner, teacher)")
                        .flows(new OAuthFlows().authorizationCode(authorizationCode).password(password))))
                .addSecurityItem(new SecurityRequirement().addList(SCHEME, "openid"));
    }

    /**
     * Via la Gateway, X-User-Id et X-User-Roles viennent du token : on les laisse vides dans Swagger.
     * En appel direct (sans Gateway), on les remplit a la main ; sans X-User-Id le service repond 401.
     */
    @Bean
    OperationCustomizer userHeadersAreOptionalInSwagger() {
        Set<String> userHeaders = Set.of(Auth.USER_ID, Auth.USER_ROLES);
        return (operation, handlerMethod) -> {
            if (operation.getParameters() != null) {
                operation.getParameters().stream()
                        .filter(p -> "header".equals(p.getIn()) && userHeaders.contains(p.getName()))
                        .forEach(p -> p.required(false).description(
                                "Rempli par la Gateway a partir du token Keycloak. A remplir seulement en appel direct."));
            }
            return operation;
        };
    }
}
