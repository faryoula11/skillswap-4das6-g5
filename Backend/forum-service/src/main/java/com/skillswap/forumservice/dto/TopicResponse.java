package com.skillswap.forumservice.dto;

import com.skillswap.forumservice.entity.Topic;
import com.skillswap.forumservice.entity.TopicStatus;

import java.time.LocalDateTime;

public record TopicResponse(
        Long id,
        String title,
        String content,
        String authorId,
        Long skillId,
        Long exchangeId,
        TopicStatus status,
        Long acceptedAnswerId,
        int answerCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static TopicResponse from(Topic t) {
        return new TopicResponse(t.getId(), t.getTitle(), t.getContent(), t.getAuthorId(), t.getSkillId(), t.getExchangeId(),
                t.getStatus(), t.getAcceptedAnswerId(), t.getAnswerCount(), t.getCreatedAt(), t.getUpdatedAt());
    }
}
