package com.skillswap.forumservice.dto;

import com.skillswap.forumservice.entity.Answer;

import java.time.LocalDateTime;

public record AnswerResponse(
        Long id,
        Long topicId,
        String authorId,
        String authorName,
        String content,
        boolean accepted,
        int score,
        boolean expert,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    /** expert = l'auteur offre la compétence du sujet (liste tenue à jour par RabbitMQ). */
    public static AnswerResponse from(Answer a, boolean expert) {
        return new AnswerResponse(a.getId(), a.getTopic().getId(), a.getAuthorId(), a.getAuthorName(), a.getContent(),
                a.isAccepted(), a.getScore(), expert, a.getCreatedAt(), a.getUpdatedAt());
    }
}
