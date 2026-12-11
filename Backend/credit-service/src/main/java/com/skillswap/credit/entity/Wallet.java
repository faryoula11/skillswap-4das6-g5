package com.skillswap.credit.entity;

import com.skillswap.credit.enums.WalletStatus;
import com.skillswap.credit.exception.ConflictException;
import com.skillswap.credit.exception.InsufficientCreditsException;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "wallet", uniqueConstraints = @UniqueConstraint(name = "uk_wallet_user", columnNames = "user_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Wallet {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Référence logique vers User Service (claim "sub" du JWT Keycloak). */
    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal balance = BigDecimal.ZERO;

    @Column(name = "total_earned", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal totalEarned = BigDecimal.ZERO;

    @Column(name = "total_spent", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal totalSpent = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private WalletStatus status = WalletStatus.ACTIVE;

    /** Verrouillage optimiste : évite la double dépense en cas d'accès concurrents. */
    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist void onCreate() { createdAt = LocalDateTime.now(); updatedAt = createdAt; }
    @PreUpdate  void onUpdate() { updatedAt = LocalDateTime.now(); }

    // ---- Logique métier ----
    private void assertActive() {
        if (status != WalletStatus.ACTIVE)
            throw new ConflictException("Portefeuille non actif (" + status + ") : " + userId);
    }

    /** Dépense (blocage de crédits). RG2 : solde jamais négatif. */
    public void debit(BigDecimal amount) {
        assertActive();
        if (balance.compareTo(amount) < 0)
            throw new InsufficientCreditsException("Solde insuffisant : " + balance + " disponible, " + amount + " requis");
        balance = balance.subtract(amount);
        totalSpent = totalSpent.add(amount);
    }

    /** Gain (transfert reçu, bonus, ajout admin). */
    public void credit(BigDecimal amount) {
        assertActive();
        balance = balance.add(amount);
        totalEarned = totalEarned.add(amount);
    }

    /** Remboursement d'un blocage : annule la dépense. */
    public void refund(BigDecimal amount) {
        balance = balance.add(amount);
        totalSpent = totalSpent.subtract(amount);
    }

    public void freeze()   { status = WalletStatus.FROZEN; }
    public void unfreeze() { status = WalletStatus.ACTIVE; }
    public void close()    { status = WalletStatus.CLOSED; }
}
