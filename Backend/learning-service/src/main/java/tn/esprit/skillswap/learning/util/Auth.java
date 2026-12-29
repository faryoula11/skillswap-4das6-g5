package tn.esprit.skillswap.learning.util;

import java.util.Arrays;

/**
 * Identite de l'appelant.
 * JwtUserFilter verifie le JWT Keycloak et remplit, quelle que soit la Gateway :
 *   X-User-Id    = claim sub (identifiant Keycloak)
 *   X-User-Roles = roles separes par des virgules (USER, ADMIN)
 * En developpement, sans token, on envoie ces en-tetes a la main (Swagger, curl, Postman).
 */
public final class Auth {

    public static final String USER_ID = "X-User-Id";
    public static final String USER_ROLES = "X-User-Roles";

    private Auth() {
    }

    public static boolean isAdmin(String roles) {
        if (roles == null || roles.isBlank()) {
            return false;
        }
        return Arrays.stream(roles.split(","))
                .map(String::trim)
                .anyMatch(role -> role.equalsIgnoreCase("ADMIN"));
    }
}
