package com.skillswap.forumservice.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.skillswap.forumservice.entity.Answer;

public interface AnswerRepository extends JpaRepository<Answer, Long> {

    /** Réponses d'un sujet : la meilleure réponse d'abord, puis par score, puis par date. */
    @Query("""
            select a from Answer a
            where a.topic.id = :topicId
            order by a.accepted desc, a.score desc, a.createdAt asc
            """)
    Page<Answer> findByTopicOrdered(@Param("topicId") Long topicId, Pageable pageable);

    @Modifying
    @Query("update Answer a set a.authorId = :anonymous where a.authorId = :authorId")
    int anonymizeAuthor(@Param("authorId") String authorId, @Param("anonymous") String anonymous);
}
