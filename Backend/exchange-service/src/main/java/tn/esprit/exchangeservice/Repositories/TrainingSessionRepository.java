
package tn.esprit.exchangeservice.Repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.exchangeservice.Entities.TrainingSession;
import tn.esprit.exchangeservice.Entities.SessionStatus;

import java.util.List;
import java.util.Optional;

public interface TrainingSessionRepository
        extends JpaRepository<TrainingSession, Long> {

    List<TrainingSession> findByExchangeId(Long exchangeId);

    // Ne charge pas la séance : permet de verrouiller l'échange avant de la lire
    @Query("SELECT s.exchangeId FROM TrainingSession s WHERE s.id = :id")
    Optional<Long> findExchangeIdBySessionId(@Param("id") Long id);

    List<TrainingSession> findByStatusIn(
            List<SessionStatus> statuses
    );


    boolean existsByExchangeId(Long exchangeId);

    Optional<TrainingSession> findByIdAndExchangeId(
            Long id,
            Long exchangeId
    );
}
