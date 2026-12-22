package com.skillswap.forumservice.security;

import java.util.Set;

/**
 * Le membre qui fait la requête : son identifiant (claim "sub"), son nom affiché
 * (claim "name", sinon "preferred_username") et ses rôles.
 */
public record AuthenticatedUser(String id, String name, Set<String> roles) {

    public boolean isAdmin() {
        return roles.contains("ADMIN");
    }
}
