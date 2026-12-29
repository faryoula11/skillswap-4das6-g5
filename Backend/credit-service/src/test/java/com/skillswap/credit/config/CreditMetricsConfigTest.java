package com.skillswap.credit.config;

import com.skillswap.credit.enums.HoldStatus;
import com.skillswap.credit.enums.WalletStatus;
import com.skillswap.credit.messaging.event.CreditLowBalanceEvent;
import com.skillswap.credit.messaging.event.CreditRefundedEvent;
import com.skillswap.credit.messaging.event.CreditTransferredEvent;
import com.skillswap.credit.repository.CreditHoldRepository;
import com.skillswap.credit.repository.WalletRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;

/** Les métriques métier exposées à Prometheus (/actuator/prometheus) ont les bonnes valeurs. */
@ExtendWith(MockitoExtension.class)
class CreditMetricsConfigTest {

    @Mock private WalletRepository wallets;
    @Mock private CreditHoldRepository holds;

    private SimpleMeterRegistry registry;
    private CreditMetricsConfig metrics;

    @BeforeEach
    void setUp() {
        lenient().when(wallets.countByStatus(WalletStatus.ACTIVE)).thenReturn(4L);
        lenient().when(wallets.countByStatus(WalletStatus.FROZEN)).thenReturn(1L);
        lenient().when(wallets.countByStatus(WalletStatus.CLOSED)).thenReturn(0L);
        lenient().when(wallets.sumAllBalances()).thenReturn(new BigDecimal("12.50"));
        lenient().when(holds.sumAllActiveHeldAmount()).thenReturn(new BigDecimal("2.00"));
        lenient().when(holds.countByStatus(HoldStatus.HELD)).thenReturn(1L);

        registry = new SimpleMeterRegistry();
        metrics = new CreditMetricsConfig(registry, wallets, holds);
    }

    @Test
    void gaugesReadCurrentValuesFromDatabase() {
        assertThat(registry.get("skillswap.credit.wallets").tag("status", "ACTIVE").gauge().value()).isEqualTo(4.0);
        assertThat(registry.get("skillswap.credit.wallets").tag("status", "FROZEN").gauge().value()).isEqualTo(1.0);
        assertThat(registry.get("skillswap.credit.balance.circulating").gauge().value()).isEqualTo(12.5);
        assertThat(registry.get("skillswap.credit.balance.held").gauge().value()).isEqualTo(2.0);
        assertThat(registry.get("skillswap.credit.holds.active").gauge().value()).isEqualTo(1.0);
    }

    @Test
    void countersFollowDomainEvents() {
        Instant now = Instant.now();
        metrics.onTransferred(new CreditTransferredEvent("e1", 42L, "learner", "teacher", new BigDecimal("2.00"), now));
        metrics.onTransferred(new CreditTransferredEvent("e2", 43L, "learner", "teacher", new BigDecimal("1.50"), now));
        metrics.onRefunded(new CreditRefundedEvent("e3", 44L, "learner", new BigDecimal("1.00"), now));
        metrics.onLowBalance(new CreditLowBalanceEvent("e4", "learner", new BigDecimal("0.50"), new BigDecimal("1.00"), now));

        assertThat(registry.get("skillswap.credit.transfers").counter().count()).isEqualTo(2.0);
        assertThat(registry.get("skillswap.credit.transfers.amount").counter().count()).isEqualTo(3.5);
        assertThat(registry.get("skillswap.credit.refunds").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("skillswap.credit.refunds.amount").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("skillswap.credit.low_balance_alerts").counter().count()).isEqualTo(1.0);
    }
}
