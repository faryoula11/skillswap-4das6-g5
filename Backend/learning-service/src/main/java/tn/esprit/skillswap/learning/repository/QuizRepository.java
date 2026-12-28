package tn.esprit.skillswap.learning.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.skillswap.learning.model.Quiz;
import tn.esprit.skillswap.learning.model.QuizStatus;

public interface QuizRepository extends JpaRepository<Quiz, Long> {

    long countByStatus(QuizStatus status);

    @Query("""
            select q from Quiz q
            where (:skillId is null or q.skillId = :skillId)
              and (:status is null or q.status = :status)
            """)
    Page<Quiz> search(@Param("skillId") Long skillId,
                      @Param("status") QuizStatus status,
                      Pageable pageable);
}
