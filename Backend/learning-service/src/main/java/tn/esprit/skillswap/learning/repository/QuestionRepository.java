package tn.esprit.skillswap.learning.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.skillswap.learning.model.Question;

public interface QuestionRepository extends JpaRepository<Question, Long> {
}
