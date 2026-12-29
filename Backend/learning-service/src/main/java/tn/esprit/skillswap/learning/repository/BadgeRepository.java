package tn.esprit.skillswap.learning.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.skillswap.learning.model.Badge;

import java.util.List;
import java.util.Optional;

public interface BadgeRepository extends JpaRepository<Badge, Long> {

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);

    List<Badge> findAllByOrderByMinScoreAsc();

    /** Le badge le plus eleve dont le seuil est atteint par le score. */
    Optional<Badge> findFirstByMinScoreLessThanEqualOrderByMinScoreDesc(int score);
}
