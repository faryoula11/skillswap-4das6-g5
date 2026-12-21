package com.skillswap.forumservice.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.skillswap.forumservice.entity.Topic;
import com.skillswap.forumservice.entity.TopicStatus;

public interface TopicRepository extends JpaRepository<Topic, Long> {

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

    @Modifying
    @Query("update Topic t set t.authorId = :anonymous where t.authorId = :authorId")
    int anonymizeAuthor(@Param("authorId") String authorId, @Param("anonymous") String anonymous);
}
