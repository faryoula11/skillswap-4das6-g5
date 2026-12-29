package com.skillswap.forumservice.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.skillswap.forumservice.entity.Topic;
import com.skillswap.forumservice.entity.TopicStatus;

public interface TopicRepository extends JpaRepository<Topic, Long>, JpaSpecificationExecutor<Topic> {

    long countByAnswerCount(int answerCount);

    long countByAcceptedAnswerIdIsNotNull();

    /** Tuiles par compétence : [skillId, skillName, nombre de sujets, sujets sans meilleure réponse]. */
    @Query("""
            select t.skillId, max(t.skillName), count(t), sum(case when t.acceptedAnswerId is null then 1 else 0 end)
            from Topic t
            group by t.skillId
            order by count(t) desc
            """)
    List<Object[]> skillStats(Pageable pageable);


    /**
     * Recherche paginée. skillId et status sont optionnels (null = pas de filtre).
     * pattern est déjà en minuscules et entouré de %, par exemple "%python%" ("%%" = tout).
     */
    @Query("""
            select t from Topic t
            where (:skillId is null or t.skillId = :skillId)
              and (:status is null or t.status = :status)
              and (lower(t.title) like :pattern or lower(t.content) like :pattern)
            """)
    Page<Topic> search(@Param("skillId") Long skillId,
                       @Param("status") TopicStatus status,
                       @Param("pattern") String pattern,
                       Pageable pageable);

    Page<Topic> findByAuthorId(String authorId, Pageable pageable);

    /** Recopie le nom actuel du membre sur tous ses sujets (seulement ceux dont le nom a changé). */
    @Modifying
    @Query("""
            update Topic t set t.authorName = :name
            where t.authorId = :authorId and (t.authorName is null or t.authorName <> :name)
            """)
    int syncAuthorName(@Param("authorId") String authorId, @Param("name") String name);

    @Modifying
    @Query("update Topic t set t.authorId = :anonymous where t.authorId = :authorId")
    int anonymizeAuthor(@Param("authorId") String authorId, @Param("anonymous") String anonymous);
}
