package com.skillswap.credit.repository;

import com.skillswap.credit.entity.CreditHold;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CreditHoldRepository extends JpaRepository<CreditHold, Long> {
    Optional<CreditHold> findByExchangeId(Long exchangeId);
    boolean existsByExchangeId(Long exchangeId);
}
