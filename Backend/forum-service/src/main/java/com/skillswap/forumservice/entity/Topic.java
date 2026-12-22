package com.skillswap.forumservice.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Un sujet du forum : une question posée par un membre à propos d'une compétence.
 * skillId et authorId sont des références logiques (pas de clé étrangère vers
 * skill-service ou user-service).
 */
@Entity
@Table(name = "topics", indexes = {
        @Index(name = "idx_topic_skill", columnList = "skill_id"),
        @Index(name = "idx_topic_author", columnList = "author_id")
})
public class Topic {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 5000)
    private String content;

    /** Identifiant du membre (claim "sub" du JWT Keycloak). */
    @Column(nullable = false, length = 64)
    private String authorId;

    /** Nom affiché de l'auteur (claim "name" ou "preferred_username" du JWT), copié à la création. */
    @Column(name = "author_name", length = 120)
    private String authorName;

    /** Compétence concernée, vérifiée auprès de skill-service à la création. */
    @Column(nullable = false)
    private Long skillId;

    /** Nom de la compétence renvoyé par skill-service au moment de la création (affichage). */
    @Column(name = "skill_name", length = 100)
    private String skillName;

    /** Échange lié (optionnel) : question posée après une séance, vérifiée auprès de exchange-service. */
    @Column(name = "exchange_id")
    private Long exchangeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TopicStatus status = TopicStatus.OPEN;

    /** Réponse choisie comme meilleure réponse par l'auteur du sujet (peut être null). */
    private Long acceptedAnswerId;

    private int answerCount;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "topic", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Answer> answers = new ArrayList<>();

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public boolean isClosed() {
        return status == TopicStatus.CLOSED;
    }

    public void close() {
        this.status = TopicStatus.CLOSED;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getAuthorId() { return authorId; }
    public void setAuthorId(String authorId) { this.authorId = authorId; }
    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }
    public String getSkillName() { return skillName; }
    public void setSkillName(String skillName) { this.skillName = skillName; }
    public Long getSkillId() { return skillId; }
    public void setSkillId(Long skillId) { this.skillId = skillId; }
    public Long getExchangeId() { return exchangeId; }
    public void setExchangeId(Long exchangeId) { this.exchangeId = exchangeId; }
    public TopicStatus getStatus() { return status; }
    public void setStatus(TopicStatus status) { this.status = status; }
    public Long getAcceptedAnswerId() { return acceptedAnswerId; }
    public void setAcceptedAnswerId(Long acceptedAnswerId) { this.acceptedAnswerId = acceptedAnswerId; }
    public int getAnswerCount() { return answerCount; }
    public void setAnswerCount(int answerCount) { this.answerCount = answerCount; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public List<Answer> getAnswers() { return answers; }
}
