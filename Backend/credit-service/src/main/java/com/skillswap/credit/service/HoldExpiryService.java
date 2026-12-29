package com.skillswap.credit.service;

import com.skillswap.credit.config.CreditRules;
import com.skillswap.credit.exception.ConflictException;
import com.skillswap.credit.exception.ResourceNotFoundException;
import com.skillswap.credit.repository.CreditHoldRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Expiration des réservations (escrow).
 * <p>
 * Problème : si un échange n'est jamais terminé ni annulé (message exchange.* perdu, échange abandonné),
 * les crédits de l'apprenant resteraient bloqués pour toujours.
 * Solution : toutes les 15 minutes, les réservations encore HELD depuis plus de
 * {@code credit.hold-expiry-hours} heures (168 h = 7 jours par défaut, réglable dans le Config Server)
 * sont remboursées à l'apprenant.
 * <p>
 * Chaque remboursement passe par {@link CreditService#refund} (sa propre transaction, verrou sur la
 * réservation, transaction REFUND, événement credit.refunded). L'identifiant d'événement
 * {@code hold-expired-<exchangeId>} évite de rembourser deux fois.
 */
@Service
public class HoldExpiryService {

    private static final Logger log = LoggerFactory.getLogger(HoldExpiryService.class);

    private final CreditHoldRepository holds;
    private final CreditService creditService;
    private final CreditRules rules;
    private final Clock clock;
    private final Counter expiredCounter;

    @Autowired
    public HoldExpiryService(CreditHoldRepository holds, CreditService creditService,
                             CreditRules rules, MeterRegistry registry) {
        this(holds, creditService, rules, registry, Clock.systemDefaultZone());
    }

    HoldExpiryService(CreditHoldRepository holds, CreditService creditService,
                      CreditRules rules, MeterRegistry registry, Clock clock) {
        this.holds = holds;
        this.creditService = creditService;
        this.rules = rules;
        this.clock = clock;
        this.expiredCounter = Counter.builder("skillswap.credit.holds.expired")
                .description("Réservations expirées remboursées automatiquement")
                .register(registry);
    }

    /** Tâche planifiée (activée par SchedulingConfig). */
    @Scheduled(fixedDelayString = "${credit.hold-expiry.check-interval:PT15M}",
               initialDelayString = "${credit.hold-expiry.initial-delay:PT2M}")
    public void scheduledExpiry() {
        int refunded = expireStaleHolds();
        if (refunded > 0) {
            log.info("{} réservation(s) expirée(s) remboursée(s) automatiquement", refunded);
        }
    }

    /**
     * Rembourse les réservations bloquées depuis trop longtemps.
     *
     * @return le nombre de réservations remboursées
     */
    public int expireStaleHolds() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minusHours(rules.holdExpiryHours());
        List<Long> exchangeIds = holds.findExpiredHeldExchangeIds(cutoff);
        int refunded = 0;
        for (Long exchangeId : exchangeIds) {
            try {
                creditService.refund(exchangeId, "hold-expired-" + exchangeId);
                expiredCounter.increment();
                refunded++;
                log.info("Réservation de l'échange #{} expirée : crédits rendus à l'apprenant", exchangeId);
            } catch (ConflictException | ResourceNotFoundException ex) {
                // Résolue entre-temps (échange terminé ou annulé pendant le traitement) : rien à faire
                log.debug("Réservation #{} ignorée : {}", exchangeId, ex.getMessage());
            }
        }
        return refunded;
    }
}
