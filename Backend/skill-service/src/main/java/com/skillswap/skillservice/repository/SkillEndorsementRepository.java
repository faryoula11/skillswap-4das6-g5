package com.skillswap.skillservice.repository;

import com.skillswap.skillservice.model.SkillEndorsement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SkillEndorsementRepository extends JpaRepository<SkillEndorsement, Long> {

    boolean existsByUserSkillIdAndEndorserUserId(Long userSkillId, String endorserUserId);

    Optional<SkillEndorsement> findByUserSkillIdAndEndorserUserId(Long userSkillId, String endorserUserId);

    long countByUserSkillId(Long userSkillId);

    List<SkillEndorsement> findByUserSkillIdOrderByCreatedAtDesc(Long userSkillId);

    @Query("SELECT e.userSkill.id, COUNT(e) FROM SkillEndorsement e GROUP BY e.userSkill.id")
    List<Object[]> countGroupedByUserSkillId();
}
