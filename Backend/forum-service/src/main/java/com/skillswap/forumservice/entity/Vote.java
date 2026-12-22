package com.skillswap.forumservice.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Le vote d'un membre sur une réponse. La contrainte d'unicité garantit
 * un seul vote par membre et par réponse.
 */
@Entity
@Table(name = "votes", uniqueConstraints =
        @UniqueConstraint(name = "uk_vote_answer_voter", columnNames = {"answer_id", "voter_id"}))
public class Vote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "answer_id")
    private Answer answer;

    @Column(nullable = false, length = 64)
    private String voterId;

    /** +1 (utile) ou -1 (pas utile). Colonne "vote_value" : "value" est un mot réservé en SQL (H2). */
    @Column(name = "vote_value", nullable = false)
    private int value;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Answer getAnswer() { return answer; }
    public void setAnswer(Answer answer) { this.answer = answer; }
    public String getVoterId() { return voterId; }
    public void setVoterId(String voterId) { this.voterId = voterId; }
    public int getValue() { return value; }
    public void setValue(int value) { this.value = value; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
