package com.skillswap.forumservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.skillswap.forumservice.entity.SkillExpert;

import java.util.List;

public interface SkillExpertRepository extends JpaRepository<SkillExpert, Long> {

    boolean existsByUserIdAndSkillId(String userId, Long skillId);

    @Query("select e.userId from SkillExpert e where e.skillId = :skillId")
    List<String> findUserIdsBySkillId(@Param("skillId") Long skillId);

    @Modifying
    @Query("delete from SkillExpert e where e.userId = :userId and e.skillId = :skillId")
    int deleteByUserIdAndSkillId(@Param("userId") String userId, @Param("skillId") Long skillId);
}
