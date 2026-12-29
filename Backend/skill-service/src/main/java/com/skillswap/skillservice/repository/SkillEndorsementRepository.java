package com.skillswap.skillservice.repository;

import com.skillswap.skillservice.model.SkillEndorsement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface SkillEndorsementRepository extends JpaRepository<SkillEndorsement, Long> {

    boolean existsByUserSkillIdAndEndorserUserId(Long userSkillId, String endorserUserId);

    Optional<SkillEndorsement> findByUserSkillIdAndEndorserUserId(Long userSkillId, String endorserUserId);

    long countByUserSkillId(Long userSkillId);

    List<SkillEndorsement> findByUserSkillIdOrderByCreatedAtDesc(Long userSkillId);

    @Query("SELECT e.userSkill.id, COUNT(e) FROM SkillEndorsement e GROUP BY e.userSkill.id")
    List<Object[]> countGroupedByUserSkillId();

    @Query("SELECT e.userSkill.id FROM SkillEndorsement e WHERE e.endorserUserId = :endorserUserId")
    Set<Long> findEndorsedUserSkillIdsByEndorser(@Param("endorserUserId") String endorserUserId);
}
