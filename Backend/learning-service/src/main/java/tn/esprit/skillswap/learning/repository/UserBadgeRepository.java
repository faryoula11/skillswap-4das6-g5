package tn.esprit.skillswap.learning.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.skillswap.learning.model.UserBadge;

import java.util.List;

public interface UserBadgeRepository extends JpaRepository<UserBadge, Long> {

    boolean existsByLearnerIdAndBadgeIdAndSkillId(String learnerId, Long badgeId, Long skillId);

    List<UserBadge> findByLearnerIdOrderByAwardedAtDesc(String learnerId);
}
