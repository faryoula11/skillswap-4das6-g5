package com.skillswap.credit.repository;

import com.skillswap.credit.entity.CreditHold;
import com.skillswap.credit.enums.HoldStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface CreditHoldRepository extends JpaRepository<CreditHold, Long> {

    Optional<CreditHold> findByExchangeId(Long exchangeId);

    boolean existsByExchangeId(Long exchangeId);

    @Query("""
        SELECT h FROM CreditHold h
        JOIN FETCH h.learnerWallet
        JOIN FETCH h.providerWallet
        WHERE h.learnerWallet.userId = :userId
           OR h.providerWallet.userId = :userId
        ORDER BY h.createdAt DESC, h.id DESC
        """)
    List<CreditHold> findForUser(@Param("userId") String userId);

    @Query("""
        SELECT h FROM CreditHold h
        JOIN FETCH h.learnerWallet
        JOIN FETCH h.providerWallet
        WHERE (h.learnerWallet.userId = :userId OR h.providerWallet.userId = :userId)
          AND h.status = :status
        ORDER BY h.createdAt DESC, h.id DESC
        """)
    List<CreditHold> findForUserByStatus(@Param("userId") String userId, @Param("status") HoldStatus status);

    @Query("""
        SELECT COALESCE(SUM(h.amount), 0)
        FROM CreditHold h
        WHERE h.learnerWallet.userId = :userId
          AND h.status = com.skillswap.credit.enums.HoldStatus.HELD
        """)
    BigDecimal sumActiveHeldAmountForLearner(@Param("userId") String userId);

    long countByLearnerWalletUserIdAndStatus(String userId, HoldStatus status);

    long countByStatus(HoldStatus status);

    @Query("SELECT COALESCE(SUM(h.amount), 0) FROM CreditHold h WHERE h.status = com.skillswap.credit.enums.HoldStatus.HELD")
    BigDecimal sumAllActiveHeldAmount();

    /** Réservations encore bloquées (HELD) créées avant la date limite : candidates au remboursement automatique. */
    @Query("""
        SELECT h.exchangeId FROM CreditHold h
        WHERE h.status = com.skillswap.credit.enums.HoldStatus.HELD
          AND h.createdAt < :cutoff
        ORDER BY h.createdAt ASC
        """)
    List<Long> findExpiredHeldExchangeIds(@Param("cutoff") LocalDateTime cutoff);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT h FROM CreditHold h
        WHERE h.exchangeId = :exchangeId
        """)
    Optional<CreditHold> findWithLockByExchangeId(
            @Param("exchangeId") Long exchangeId
    );
}
