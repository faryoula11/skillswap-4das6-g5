package com.skillswap.skillservice.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Nom affiché d'un membre, recopié depuis son jeton Keycloak (claim "name", sinon "preferred_username").
 * Permet d'afficher « Sarra Ben Ali » au lieu d'un identifiant technique dans les listes de mentors,
 * les cercles d'échange et les recommandations.
 */
@Entity
@Table(name = "member_names")
public class MemberName {

    @Id
    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public MemberName() {
    }

    public MemberName(String userId, String displayName) {
        this.userId = userId;
        this.displayName = displayName;
        this.updatedAt = Instant.now();
    }

    public String getUserId() {
        return userId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
