package com.skillswap.credit.repository;

import com.skillswap.credit.entity.Wallet;
import com.skillswap.credit.enums.WalletStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface WalletRepository extends JpaRepository<Wallet, Long> {

    Optional<Wallet> findByUserId(String userId);

    boolean existsByUserId(String userId);

    Page<Wallet> findByStatus(WalletStatus status, Pageable pageable);

    Page<Wallet> findByUserIdContainingIgnoreCase(String userId, Pageable pageable);

    Page<Wallet> findByStatusAndUserIdContainingIgnoreCase(WalletStatus status, String userId, Pageable pageable);

    long countByStatus(WalletStatus status);

    @Query("SELECT COALESCE(SUM(w.balance), 0) FROM Wallet w")
    java.math.BigDecimal sumAllBalances();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT w FROM Wallet w
        WHERE w.userId = :userId
        """)
    Optional<Wallet> findWithLockByUserId(
            @Param("userId") String userId
    );
}
