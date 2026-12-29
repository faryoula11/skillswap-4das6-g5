package com.skillswap.forumservice.dto;

import com.skillswap.forumservice.entity.Topic;
import com.skillswap.forumservice.entity.TopicStatus;

import java.time.LocalDateTime;

/**
 * Un sujet tel qu'affiché dans le fil.
 * acceptedAnswer : aperçu de la meilleure réponse (null s'il n'y en a pas) ; affiché directement dans le fil.
 */
public record TopicResponse(
        Long id,
        String title,
        String content,
        String authorId,
        String authorName,
        Long skillId,
        String skillName,
        Long exchangeId,
        TopicStatus status,
        Long acceptedAnswerId,
        int answerCount,
        AnswerResponse acceptedAnswer,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static TopicResponse from(Topic t) {
        return from(t, null);
    }

    public static TopicResponse from(Topic t, AnswerResponse acceptedAnswer) {
        return new TopicResponse(t.getId(), t.getTitle(), t.getContent(), t.getAuthorId(), t.getAuthorName(),
                t.getSkillId(), t.getSkillName(), t.getExchangeId(), t.getStatus(), t.getAcceptedAnswerId(),
                t.getAnswerCount(), acceptedAnswer, t.getCreatedAt(), t.getUpdatedAt());
    }
}
