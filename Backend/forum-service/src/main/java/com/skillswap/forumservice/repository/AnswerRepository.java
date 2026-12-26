package com.skillswap.forumservice.repository;

import java.util.List;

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

    /** Membres qui répondent le plus : [authorId, authorName, réponses, meilleures réponses]. */
    @Query("""
            select a.authorId, max(a.authorName), count(a), sum(case when a.accepted = true then 1 else 0 end)
            from Answer a
            where a.authorId <> 'deleted-user'
            group by a.authorId
            order by sum(case when a.accepted = true then 1 else 0 end) desc, count(a) desc
            """)
    List<Object[]> activeAuthors(Pageable pageable);

    /** Compétences où un membre répond le plus : [skillId, skillName]. */
    @Query("""
            select t.skillId, max(t.skillName)
            from Answer a join a.topic t
            where a.authorId = :authorId
            group by t.skillId
            order by count(a) desc
            """)
    List<Object[]> topSkillsOf(@Param("authorId") String authorId, Pageable pageable);

    /** Recopie le nom actuel du membre sur toutes ses réponses (seulement celles dont le nom a changé). */
    @Modifying
    @Query("""
            update Answer a set a.authorName = :name
            where a.authorId = :authorId and (a.authorName is null or a.authorName <> :name)
            """)
    int syncAuthorName(@Param("authorId") String authorId, @Param("name") String name);

    @Modifying
    @Query("update Answer a set a.authorId = :anonymous where a.authorId = :authorId")
    int anonymizeAuthor(@Param("authorId") String authorId, @Param("anonymous") String anonymous);
}
