package com.skillswap.skillservice.model;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Endorsement (parrainage / recommandation) d'un pair sur la compétence OFFERED d'un mentor.
 * Contrainte d'unicité : un membre ne peut recommander qu'une seule fois une même déclaration.
 */
@Entity
@Table(
    name = "skill_endorsements",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_endorsement_user_skill_endorser",
            columnNames = {"user_skill_id", "endorser_user_id"}
        )
    }
)
public class SkillEndorsement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_skill_id", nullable = false)
    private UserSkill userSkill;

    @Column(name = "endorser_user_id", nullable = false, length = 100)
    private String endorserUserId;

    @Column(length = 255)
    private String comment;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public SkillEndorsement() {
    }

    public SkillEndorsement(UserSkill userSkill, String endorserUserId, String comment) {
        this.userSkill = userSkill;
        this.endorserUserId = endorserUserId;
        this.comment = comment;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public UserSkill getUserSkill() {
        return userSkill;
    }

    public void setUserSkill(UserSkill userSkill) {
        this.userSkill = userSkill;
    }

    public String getEndorserUserId() {
        return endorserUserId;
    }

    public void setEndorserUserId(String endorserUserId) {
        this.endorserUserId = endorserUserId;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
