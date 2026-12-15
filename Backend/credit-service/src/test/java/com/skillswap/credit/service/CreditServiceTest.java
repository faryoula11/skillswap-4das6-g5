package com.skillswap.credit.service;

import com.skillswap.credit.dto.*;
import com.skillswap.credit.entity.*;
import com.skillswap.credit.enums.*;
import com.skillswap.credit.exception.*;
import com.skillswap.credit.mapper.CreditMapper;
import com.skillswap.credit.messaging.event.*;
import com.skillswap.credit.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CreditServiceTest {

    @Mock private WalletRepository wallets;
    @Mock private TransactionRepository transactions;
    @Mock private CreditHoldRepository holds;
    @Mock private ProcessedEventRepository events;
    @Mock private ApplicationEventPublisher domainEvents;

    private CreditService service;

    @BeforeEach
    void setUp() {
        service = new CreditService(
                wallets, transactions, holds, events,
                new CreditMapper(), domainEvents,
                new BigDecimal("3.00"), new BigDecimal("1.00")
        );
    }

    @Test
    void myWalletCreatesNewWalletWithWelcomeBonus() {
        when(wallets.findByUserId("user-1")).thenReturn(Optional.empty());
        when(wallets.saveAndFlush(any(Wallet.class))).thenAnswer(inv -> {
            Wallet w = inv.getArgument(0);
            w.setId(1L);
            return w;
        });

        WalletResponse response = service.myWallet("user-1");

        assertThat(response.userId()).isEqualTo("user-1");
        assertThat(response.balance()).isEqualByComparingTo("3.00");
        assertThat(response.totalEarned()).isEqualByComparingTo("3.00");
        assertThat(response.status()).isEqualTo(WalletStatus.ACTIVE);

        ArgumentCaptor<Transaction> txCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactions).save(txCaptor.capture());
        assertThat(txCaptor.getValue().getType()).isEqualTo(TransactionType.WELCOME_BONUS);
        assertThat(txCaptor.getValue().getAmount()).isEqualByComparingTo("3.00");
    }

    @Test
    void myWalletSummaryIncludesHeldAndLowBalanceFlags() {
        Wallet wallet = Wallet.builder().id(1L).userId("user-1").balance(new BigDecimal("1.00"))
                .totalEarned(new BigDecimal("3.00")).totalSpent(new BigDecimal("2.00")).build();
        when(wallets.findByUserId("user-1")).thenReturn(Optional.of(wallet));
        when(holds.sumActiveHeldAmountForLearner("user-1")).thenReturn(new BigDecimal("2.00"));
        when(holds.countByLearnerWalletUserIdAndStatus("user-1", HoldStatus.HELD)).thenReturn(1L);

        WalletSummaryResponse summary = service.myWalletSummary("user-1");

        assertThat(summary.availableBalance()).isEqualByComparingTo("1.00");
        assertThat(summary.heldBalance()).isEqualByComparingTo("2.00");
        assertThat(summary.totalBalance()).isEqualByComparingTo("3.00");
        assertThat(summary.lowBalance()).isTrue();
        assertThat(summary.activeHoldsCount()).isEqualTo(1L);
    }

    @Test
    void reserveDebitsLearnerAndPublishesLowBalanceEvent() {
        Wallet learner = Wallet.builder().id(1L).userId("learner-1").balance(new BigDecimal("3.00")).build();
        Wallet provider = Wallet.builder().id(2L).userId("teacher-1").balance(new BigDecimal("5.00")).build();

        when(events.existsById("evt-1")).thenReturn(false);
        when(wallets.findWithLockByUserId("learner-1")).thenReturn(Optional.of(learner));
        when(wallets.findWithLockByUserId("teacher-1")).thenReturn(Optional.of(provider));
        when(holds.existsByExchangeId(42L)).thenReturn(false);
        when(holds.save(any(CreditHold.class))).thenAnswer(inv -> {
            CreditHold h = inv.getArgument(0);
            h.setId(10L);
            return h;
        });

        HoldResponse response = service.reserve(
                new HoldRequest(42L, "learner-1", "teacher-1", new BigDecimal("2.00"), "evt-1"));

        assertThat(response.status()).isEqualTo(HoldStatus.HELD);
        assertThat(learner.getBalance()).isEqualByComparingTo("1.00");
        verify(domainEvents).publishEvent(any(CreditLowBalanceEvent.class));
        verify(events).save(any(ProcessedEvent.class));
    }

    @Test
    void reserveFailsWithInsufficientCredits() {
        Wallet learner = Wallet.builder().id(1L).userId("learner-1").balance(new BigDecimal("1.00")).build();
        Wallet provider = Wallet.builder().id(2L).userId("teacher-1").balance(new BigDecimal("5.00")).build();

        when(events.existsById("evt-2")).thenReturn(false);
        when(wallets.findWithLockByUserId("learner-1")).thenReturn(Optional.of(learner));
        when(wallets.findWithLockByUserId("teacher-1")).thenReturn(Optional.of(provider));
        when(holds.existsByExchangeId(43L)).thenReturn(false);

        assertThatThrownBy(() -> service.reserve(
                new HoldRequest(43L, "learner-1", "teacher-1", new BigDecimal("2.00"), "evt-2")))
                .isInstanceOf(InsufficientCreditsException.class);
    }

    @Test
    void releaseTransfersCreditsAndPublishesEvent() {
        Wallet learner = Wallet.builder().id(1L).userId("learner-1").balance(new BigDecimal("1.00")).build();
        Wallet provider = Wallet.builder().id(2L).userId("teacher-1").balance(new BigDecimal("5.00")).build();
        CreditHold hold = CreditHold.builder().id(10L).exchangeId(42L)
                .learnerWallet(learner).providerWallet(provider).amount(new BigDecimal("2.00")).build();

        when(events.existsById("evt-rel")).thenReturn(false);
        when(holds.findWithLockByExchangeId(42L)).thenReturn(Optional.of(hold));
        when(wallets.findWithLockByUserId("teacher-1")).thenReturn(Optional.of(provider));

        HoldResponse response = service.release(42L, "evt-rel");

        assertThat(response.status()).isEqualTo(HoldStatus.RELEASED);
        assertThat(provider.getBalance()).isEqualByComparingTo("7.00");
        verify(transactions, times(2)).save(any(Transaction.class));
        verify(domainEvents).publishEvent(any(CreditTransferredEvent.class));
    }

    @Test
    void refundRestoresLearnerBalanceAndPublishesEvent() {
        Wallet learner = Wallet.builder().id(1L).userId("learner-1")
                .balance(new BigDecimal("1.00")).totalSpent(new BigDecimal("2.00")).build();
        Wallet provider = Wallet.builder().id(2L).userId("teacher-1").balance(new BigDecimal("5.00")).build();
        CreditHold hold = CreditHold.builder().id(10L).exchangeId(42L)
                .learnerWallet(learner).providerWallet(provider).amount(new BigDecimal("2.00")).build();

        when(events.existsById("evt-ref")).thenReturn(false);
        when(holds.findWithLockByExchangeId(42L)).thenReturn(Optional.of(hold));
        when(wallets.findWithLockByUserId("learner-1")).thenReturn(Optional.of(learner));

        HoldResponse response = service.refund(42L, "evt-ref");

        assertThat(response.status()).isEqualTo(HoldStatus.REFUNDED);
        assertThat(learner.getBalance()).isEqualByComparingTo("3.00");
        assertThat(learner.getTotalSpent()).isEqualByComparingTo("0.00");
        verify(domainEvents).publishEvent(any(CreditRefundedEvent.class));
    }

    @Test
    void adminCanFreezeAndCloseWallet() {
        Wallet wallet = Wallet.builder().id(1L).userId("user-1").balance(new BigDecimal("3.00")).build();
        when(wallets.findWithLockByUserId("user-1")).thenReturn(Optional.of(wallet));
        when(wallets.save(any(Wallet.class))).thenAnswer(inv -> inv.getArgument(0));

        WalletResponse frozen = service.updateWalletStatus("user-1", WalletStatus.FROZEN, "Modération");
        assertThat(frozen.status()).isEqualTo(WalletStatus.FROZEN);

        service.closeWallet("user-1");
        assertThat(wallet.getStatus()).isEqualTo(WalletStatus.CLOSED);
    }

    @Test
    void handleUserRegisteredIsIdempotent() {
        when(events.existsById("reg-1")).thenReturn(true);

        service.handleUserRegistered(new UserRegisteredEvent("reg-1", "u-1", null, "molka", "m@e.tn", Instant.now()));

        verify(wallets, never()).findByUserId(any());
        verify(wallets, never()).saveAndFlush(any());
    }
}
