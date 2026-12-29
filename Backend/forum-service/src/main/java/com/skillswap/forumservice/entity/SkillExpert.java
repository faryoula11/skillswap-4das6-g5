package com.skillswap.forumservice.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Copie locale de "qui offre quelle compétence", remplie par les messages
 * userskill.created / userskill.deleted envoyés par skill-service (RabbitMQ).
 * Sert à afficher le badge "expert" sur une réponse sans appeler skill-service.
 */
@Entity
@Table(name = "skill_experts", uniqueConstraints =
        @UniqueConstraint(name = "uk_expert_user_skill", columnNames = {"user_id", "skill_id"}))
public class SkillExpert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "skill_id", nullable = false)
    private Long skillId;

    @Column(nullable = false)
    private LocalDateTime since;

    protected SkillExpert() {
    }

    public SkillExpert(String userId, Long skillId) {
        this.userId = userId;
        this.skillId = skillId;
    }

    @PrePersist
    void onCreate() {
        since = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getUserId() { return userId; }
    public Long getSkillId() { return skillId; }
    public LocalDateTime getSince() { return since; }
}
