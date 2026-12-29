package tn.esprit.exchangeservice.Repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.exchangeservice.Entities.Exchange;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;


import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;


public interface ExchangeRepository extends
        JpaRepository<Exchange, Long>,
        JpaSpecificationExecutor<Exchange> {

    interface StatusCount {
        ExchangeStatus getStatus();
        long getAmount();
    }

    @Query("select e.status as status, count(e) as amount from Exchange e group by e.status")
    List<StatusCount> countByExchangeStatus();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Exchange> findWithLockById(Long id);

    boolean existsByRequesterKeycloakIdAndReceiverKeycloakIdAndSkillIdAndStatusIn(
            String requesterKeycloakId,
            String receiverKeycloakId,
            Long skillId,
            Collection<ExchangeStatus> statuses
    );

    List<Exchange> findByRequesterIdOrReceiverId(
            Long requesterId,
            Long receiverId
    );


    List<Exchange> findByRequesterKeycloakIdOrReceiverKeycloakId(
            String requesterKeycloakId,
            String receiverKeycloakId
    );


    @Query("""
    SELECT e FROM Exchange e
    WHERE (
        e.requesterKeycloakId = :userId
        OR e.receiverKeycloakId = :userId
    )
    AND (:status IS NULL OR e.status = :status)
    """)
    Page<Exchange> findMyExchangeHistory(
            @Param("userId") String userId,
            @Param("status") ExchangeStatus status,
            Pageable pageable
    );


}