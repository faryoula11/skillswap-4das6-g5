package com.skillswap.credit.repository;

import com.skillswap.credit.entity.CreditHold;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CreditHoldRepository extends JpaRepository<CreditHold, Long> {
    Optional<CreditHold> findByExchangeId(Long exchangeId);
    boolean existsByExchangeId(Long exchangeId);

    @Query("""
    SELECT h FROM CreditHold h
    WHERE h.learnerWallet.userId = :userId
       OR h.providerWallet.userId = :userId
    """)
    List<CreditHold> findForUser(@Param("userId") String userId);


    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT h FROM CreditHold h
    WHERE h.exchangeId = :exchangeId
    """)
    Optional<CreditHold> findWithLockByExchangeId(
            @Param("exchangeId") Long exchangeId
    );


}
