package com.skillswap.forumservice.security;

import java.util.Set;

/** Le membre qui fait la requête : son identifiant (claim "sub") et ses rôles. */
public record AuthenticatedUser(String id, Set<String> roles) {

    public boolean isAdmin() {
        return roles.contains("ADMIN");
    }
}
