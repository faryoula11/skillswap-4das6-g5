package com.skillswap.credit.repository;

import com.skillswap.credit.entity.*;
import com.skillswap.credit.enums.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class RepositoryTests {

    @Autowired WalletRepository wallets;
    @Autowired TransactionRepository transactions;
    @Autowired CreditHoldRepository holds;
    @Autowired ProcessedEventRepository processed;

    private Wallet newWallet(String userId) {
        return wallets.saveAndFlush(Wallet.builder().userId(userId).build());
    }

    @Test
    void walletIsCreatedWithDefaults() {
        Wallet w = newWallet("u-1");
        assertThat(w.getId()).isNotNull();
        assertThat(w.getBalance()).isEqualByComparingTo("0");
        assertThat(w.getStatus()).isEqualTo(WalletStatus.ACTIVE);
        assertThat(wallets.findByUserId("u-1")).isPresent();
    }

    @Test
    void userIdMustBeUnique() {
        newWallet("u-1");
        assertThatThrownBy(() -> newWallet("u-1")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void transactionsArePagedPerWallet() {
        Wallet w = newWallet("u-1");
        for (int i = 0; i < 3; i++) {
            transactions.save(Transaction.builder().wallet(w).type(TransactionType.ADMIN_ADJUSTMENT)
                    .amount(BigDecimal.ONE).balanceAfter(BigDecimal.valueOf(i + 1)).status(TransactionStatus.COMPLETED).build());
        }
        assertThat(transactions.findByWalletId(w.getId(), PageRequest.of(0, 2)).getContent()).hasSize(2);
        assertThat(transactions.findByWalletIdAndType(w.getId(), TransactionType.HOLD, PageRequest.of(0, 5))).isEmpty();
    }

    @Test
    void onlyOneHoldPerExchange() {
        Wallet a = newWallet("u-1"), b = newWallet("u-2");
        holds.saveAndFlush(CreditHold.builder().exchangeId(42L).learnerWallet(a).providerWallet(b).amount(new BigDecimal("2")).build());
        assertThat(holds.findByExchangeId(42L)).isPresent();
        assertThatThrownBy(() -> holds.saveAndFlush(CreditHold.builder().exchangeId(42L)
                .learnerWallet(a).providerWallet(b).amount(BigDecimal.ONE).build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void processedEventIsRemembered() {
        processed.saveAndFlush(ProcessedEvent.builder().eventId("evt-1").eventType("exchange.completed").build());
        assertThat(processed.existsById("evt-1")).isTrue();
        assertThat(processed.existsById("evt-2")).isFalse();
    }
}
