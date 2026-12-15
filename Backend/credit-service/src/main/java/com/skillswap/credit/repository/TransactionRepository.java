package com.skillswap.credit.repository;

import com.skillswap.credit.entity.Transaction;
import com.skillswap.credit.enums.TransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface TransactionRepository extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {
    Page<Transaction> findByWalletId(Long walletId, Pageable pageable);
    Page<Transaction> findByWalletIdAndType(Long walletId, TransactionType type, Pageable pageable);
}
