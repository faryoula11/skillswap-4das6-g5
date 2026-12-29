package com.skillswap.credit.service;

import com.skillswap.credit.config.CreditRules;
import com.skillswap.credit.exception.ConflictException;
import com.skillswap.credit.repository.CreditHoldRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HoldExpiryServiceTest {

    @Mock private CreditHoldRepository holds;
    @Mock private CreditService creditService;

    private SimpleMeterRegistry registry;
    private HoldExpiryService expiry;

    /** « Maintenant » figé au 29/12/2026 12:00 pour vérifier la date limite calculée. */
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        CreditRules rules = new CreditRules(new BigDecimal("3.00"), new BigDecimal("1.00"), "test", 48);
        expiry = new HoldExpiryService(holds, creditService, rules, registry, clock);
    }

    @Test
    void refundsHoldsOlderThanConfiguredDelay() {
        when(holds.findExpiredHeldExchangeIds(any())).thenReturn(List.of(11L, 12L));

        int refunded = expiry.expireStaleHolds();

        assertThat(refunded).isEqualTo(2);
        // date limite = maintenant - 48 h
        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(holds).findExpiredHeldExchangeIds(cutoff.capture());
        assertThat(cutoff.getValue()).isEqualTo(LocalDateTime.of(2026, 12, 27, 12, 0));
        // identifiant d'événement stable : un 2e passage ne rembourse pas deux fois
        verify(creditService).refund(11L, "hold-expired-11");
        verify(creditService).refund(12L, "hold-expired-12");
        assertThat(registry.get("skillswap.credit.holds.expired").counter().count()).isEqualTo(2.0);
    }

    @Test
    void skipsHoldResolvedInTheMeantime() {
        when(holds.findExpiredHeldExchangeIds(any())).thenReturn(List.of(21L, 22L));
        when(creditService.refund(21L, "hold-expired-21")).thenThrow(new ConflictException("Réservation déjà résolue"));

        int refunded = expiry.expireStaleHolds();

        assertThat(refunded).isEqualTo(1);
        verify(creditService).refund(22L, "hold-expired-22");
        assertThat(registry.get("skillswap.credit.holds.expired").counter().count()).isEqualTo(1.0);
    }

    @Test
    void doesNothingWhenNoHoldIsExpired() {
        when(holds.findExpiredHeldExchangeIds(any())).thenReturn(List.of());

        assertThat(expiry.expireStaleHolds()).isZero();
        verifyNoInteractions(creditService);
    }
}
