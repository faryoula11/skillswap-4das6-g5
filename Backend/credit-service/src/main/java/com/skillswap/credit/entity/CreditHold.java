package com.skillswap.credit.entity;

import com.skillswap.credit.enums.HoldStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Escrow : crédits de l'apprenant réservés pour un échange, en attente de transfert ou de remboursement. */
@Entity
@Table(name = "credit_hold", uniqueConstraints = @UniqueConstraint(name = "uk_hold_exchange", columnNames = "exchange_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CreditHold {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exchange_id", nullable = false)
    private Long exchangeId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "learner_wallet_id", nullable = false)
    private Wallet learnerWallet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_wallet_id", nullable = false)
    private Wallet providerWallet;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private HoldStatus status = HoldStatus.HELD;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @PrePersist void onCreate() { createdAt = LocalDateTime.now(); }
}
