package tn.esprit.skillswap.learning.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Verifie la signature, l'expiration et l'issuer des JWT. Les cles sont telechargees au premier appel. */
@Configuration
public class JwtConfig {

    @Bean
    JwtDecoder jwtDecoder(
            @Value("${KEYCLOAK_ISSUER:${learning.keycloak.realm-url:http://localhost:8180/realms/skillswap}}") String issuer,
            @Value("${KEYCLOAK_JWK_SET_URI:}") String jwkSetUri) {
        // Dans Docker, les cles se telechargent sur http://keycloak:8180 alors que l'issuer reste localhost.
        String keys = jwkSetUri.isBlank() ? issuer + "/protocol/openid-connect/certs" : jwkSetUri;
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(keys).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }
}
