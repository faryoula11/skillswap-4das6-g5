package com.skillswap.skillservice.model;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Relation de prérequis pédagogique interne au catalogue :
 * « Pour apprendre `skill`, il est recommandé ou indispensable de connaître `prerequisiteSkill` ».
 * Stockée dans MySQL (périmètre catalogue de skill-service, distinct du moteur Neo4j MS7).
 */
@Entity
@Table(
    name = "skill_prerequisites",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_skill_prerequisite", columnNames = {"skill_id", "prerequisite_skill_id"})
    }
)
public class SkillPrerequisite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "skill_id", nullable = false)
    private Skill skill;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "prerequisite_skill_id", nullable = false)
    private Skill prerequisiteSkill;

    @Column(length = 250)
    private String reason;

    @Column(nullable = false)
    private boolean mandatory = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public SkillPrerequisite() {
    }

    public SkillPrerequisite(Skill skill, Skill prerequisiteSkill, String reason, boolean mandatory) {
        this.skill = skill;
        this.prerequisiteSkill = prerequisiteSkill;
        this.reason = reason;
        this.mandatory = mandatory;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Skill getSkill() {
        return skill;
    }

    public void setSkill(Skill skill) {
        this.skill = skill;
    }

    public Skill getPrerequisiteSkill() {
        return prerequisiteSkill;
    }

    public void setPrerequisiteSkill(Skill prerequisiteSkill) {
        this.prerequisiteSkill = prerequisiteSkill;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public boolean isMandatory() {
        return mandatory;
    }

    public void setMandatory(boolean mandatory) {
        this.mandatory = mandatory;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
