package tn.esprit.skillswap.learning.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.skillswap.learning.model.Progress;

import java.util.List;
import java.util.Optional;

public interface ProgressRepository extends JpaRepository<Progress, Long> {

    Optional<Progress> findByLearnerIdAndSkillId(String learnerId, Long skillId);

    List<Progress> findByLearnerIdOrderBySkillIdAsc(String learnerId);
}
