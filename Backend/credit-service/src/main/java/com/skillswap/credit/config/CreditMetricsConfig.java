package com.skillswap.credit.config;

import com.skillswap.credit.enums.HoldStatus;
import com.skillswap.credit.enums.WalletStatus;
import com.skillswap.credit.messaging.event.CreditLowBalanceEvent;
import com.skillswap.credit.messaging.event.CreditRefundedEvent;
import com.skillswap.credit.messaging.event.CreditTransferredEvent;
import com.skillswap.credit.repository.CreditHoldRepository;
import com.skillswap.credit.repository.WalletRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;

/**
 * Métriques métier du credit-service, exposées sur /actuator/prometheus
 * et affichées dans le tableau de bord Grafana « Credit Service ».
 * <ul>
 *   <li>Jauges (valeur lue en base à chaque collecte) : portefeuilles par statut,
 *       crédits en circulation, crédits bloqués, réservations en cours.</li>
 *   <li>Compteurs (incrémentés sur les événements du domaine, après commit) :
 *       transferts, remboursements, alertes de solde faible.</li>
 * </ul>
 */
@Configuration
public class CreditMetricsConfig {

    private final Counter transfers;
    private final Counter transferredCredits;
    private final Counter refunds;
    private final Counter refundedCredits;
    private final Counter lowBalanceAlerts;

    public CreditMetricsConfig(MeterRegistry registry,
                               WalletRepository wallets,
                               CreditHoldRepository holds) {
        for (WalletStatus status : WalletStatus.values()) {
            Gauge.builder("skillswap.credit.wallets", wallets, repo -> repo.countByStatus(status))
                    .description("Nombre de portefeuilles par statut")
                    .tag("status", status.name())
                    .register(registry);
        }
        Gauge.builder("skillswap.credit.balance.circulating", wallets, repo -> toDouble(repo.sumAllBalances()))
                .description("Somme des soldes disponibles (crédits-temps)")
                .register(registry);
        Gauge.builder("skillswap.credit.balance.held", holds, repo -> toDouble(repo.sumAllActiveHeldAmount()))
                .description("Crédits bloqués en escrow")
                .register(registry);
        Gauge.builder("skillswap.credit.holds.active", holds, repo -> repo.countByStatus(HoldStatus.HELD))
                .description("Réservations (escrow) en cours")
                .register(registry);

        transfers = Counter.builder("skillswap.credit.transfers")
                .description("Échanges terminés : crédits transférés à l'enseignant")
                .register(registry);
        transferredCredits = Counter.builder("skillswap.credit.transfers.amount")
                .description("Total des crédits transférés")
                .register(registry);
        refunds = Counter.builder("skillswap.credit.refunds")
                .description("Échanges annulés : crédits rendus à l'apprenant")
                .register(registry);
        refundedCredits = Counter.builder("skillswap.credit.refunds.amount")
                .description("Total des crédits remboursés")
                .register(registry);
        lowBalanceAlerts = Counter.builder("skillswap.credit.low_balance_alerts")
                .description("Alertes de solde faible émises")
                .register(registry);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTransferred(CreditTransferredEvent event) {
        transfers.increment();
        transferredCredits.increment(toDouble(event.amount()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRefunded(CreditRefundedEvent event) {
        refunds.increment();
        refundedCredits.increment(toDouble(event.amount()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onLowBalance(CreditLowBalanceEvent event) {
        lowBalanceAlerts.increment();
    }

    private static double toDouble(BigDecimal value) {
        return value == null ? 0.0 : value.doubleValue();
    }
}
