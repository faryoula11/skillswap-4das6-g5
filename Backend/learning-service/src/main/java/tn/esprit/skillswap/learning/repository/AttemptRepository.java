package tn.esprit.skillswap.learning.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.skillswap.learning.model.Attempt;

public interface AttemptRepository extends JpaRepository<Attempt, Long> {

    long countByQuizIdAndLearnerId(Long quizId, String learnerId);

    boolean existsByQuizId(Long quizId);

    Page<Attempt> findByLearnerIdOrderByTakenAtDesc(String learnerId, Pageable pageable);
}
