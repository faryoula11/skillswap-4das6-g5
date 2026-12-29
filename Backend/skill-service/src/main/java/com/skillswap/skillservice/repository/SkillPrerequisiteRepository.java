package com.skillswap.skillservice.repository;

import com.skillswap.skillservice.model.SkillPrerequisite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SkillPrerequisiteRepository extends JpaRepository<SkillPrerequisite, Long> {

    List<SkillPrerequisite> findBySkillIdOrderByMandatoryDescIdAsc(Long skillId);

    List<SkillPrerequisite> findByPrerequisiteSkillIdOrderByIdAsc(Long prerequisiteSkillId);

    boolean existsBySkillIdAndPrerequisiteSkillId(Long skillId, Long prerequisiteSkillId);

    Optional<SkillPrerequisite> findBySkillIdAndPrerequisiteSkillId(Long skillId, Long prerequisiteSkillId);

    void deleteBySkillIdOrPrerequisiteSkillId(Long skillId, Long prerequisiteSkillId);
}
