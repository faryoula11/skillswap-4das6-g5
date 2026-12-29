package tn.esprit.skillswap.learning.config;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.Scopes;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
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
    static final String BEARER = "bearer";
    private static final String PROBLEM = "Problem";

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
                        .description("Quiz, tentatives, scores, badges, progression et certificats. "
                                + "Les erreurs suivent le format Problem Details (RFC 7807)."))
                .addServersItem(new Server().url("http://localhost:8090").description("API Gateway (token Keycloak)"))
                .addServersItem(new Server().url("http://localhost:" + port)
                        .description("learning-service direct (en-tetes X-User-Id / X-User-Roles a la main)"))
                .components(new Components().addSecuritySchemes(SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.OAUTH2)
                        .description("Connexion avec un compte du realm skillswap (learner, teacher)")
                        .flows(new OAuthFlows().authorizationCode(authorizationCode).password(password)))
                        .addSecuritySchemes(BEARER, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Coller un access_token Keycloak deja obtenu (sans le mot Bearer)"))
                        .addSchemas(PROBLEM, problemSchema())
                        // Reponses d'erreur communes : les controleurs les citent avec @ApiResponse(ref = "...")
                        .addResponses("BadRequest", problem(400, "Donnees invalides",
                                "Certains champs sont invalides.", Map.of("title", "Le titre est obligatoire")))
                        .addResponses("Unauthorized", problem(401, "Non authentifie",
                                "Token Keycloak invalide ou expire.", null))
                        .addResponses("Forbidden", problem(403, "Acces interdit",
                                "Action reservee au role ADMIN.", null))
                        .addResponses("NotFound", problem(404, "Introuvable", "Quiz 999 introuvable", null))
                        .addResponses("Conflict", problem(409, "Regle metier", "Ce quiz n'est pas publie.", null)))
                // Deux connexions au choix : Keycloak (OAuth2) ou jeton bearer colle a la main
                .addSecurityItem(new SecurityRequirement().addList(SCHEME, "openid"))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    /** Format des erreurs renvoyees par ApiExceptionHandler. */
    private static Schema<?> problemSchema() {
        return new ObjectSchema()
                .description("Erreur au format Problem Details (RFC 7807)")
                .addProperty("type", new StringSchema())
                .addProperty("title", new StringSchema())
                .addProperty("status", new IntegerSchema())
                .addProperty("detail", new StringSchema())
                .addProperty("instance", new StringSchema())
                .addProperty("errors", new ObjectSchema()
                        .additionalProperties(new StringSchema())
                        .description("Facultatif : message par champ invalide"));
    }

    private static ApiResponse problem(int status, String title, String detail, Map<String, String> errors) {
        Map<String, Object> example = new LinkedHashMap<>();
        example.put("type", "about:blank");
        example.put("title", title);
        example.put("status", status);
        example.put("detail", detail);
        example.put("instance", "/api/quizzes");
        if (errors != null) {
            example.put("errors", errors);
        }
        return new ApiResponse()
                .description(title)
                .content(new Content().addMediaType("application/problem+json", new MediaType()
                        .schema(new Schema<>().$ref(PROBLEM))
                        .example(example)));
    }

    /** Affiche les codes de retour dans l'ordre (200, 400, 401...). */
    @Bean
    OpenApiCustomizer sortedReturnCodes() {
        return api -> api.getPaths().values().stream()
                .flatMap(path -> path.readOperations().stream())
                .forEach(operation -> {
                    ApiResponses sorted = new ApiResponses();
                    new TreeMap<>(operation.getResponses()).forEach(sorted::addApiResponse);
                    operation.setResponses(sorted);
                });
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
