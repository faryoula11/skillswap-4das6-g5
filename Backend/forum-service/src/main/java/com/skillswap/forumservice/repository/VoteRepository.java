package com.skillswap.forumservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.skillswap.forumservice.entity.Vote;

import java.util.List;
import java.util.Optional;

public interface VoteRepository extends JpaRepository<Vote, Long> {

    Optional<Vote> findByAnswerIdAndVoterId(Long answerId, String voterId);

    @Query("select coalesce(sum(v.value), 0) from Vote v where v.answer.id = :answerId")
    int sumByAnswerId(@Param("answerId") Long answerId);

    @Query("select v.answer.id from Vote v where v.voterId = :voterId")
    List<Long> findAnswerIdsByVoterId(@Param("voterId") String voterId);

    @Modifying
    @Query("delete from Vote v where v.voterId = :voterId")
    int deleteByVoterId(@Param("voterId") String voterId);

    @Modifying
    @Query("delete from Vote v where v.answer.id = :answerId")
    int deleteByAnswerId(@Param("answerId") Long answerId);

    @Modifying
    @Query("delete from Vote v where v.answer.id in (select a.id from Answer a where a.topic.id = :topicId)")
    int deleteByTopicId(@Param("topicId") Long topicId);
}
