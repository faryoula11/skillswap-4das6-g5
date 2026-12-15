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
    public boolean isActive() {
        return status == WalletStatus.ACTIVE;
    }

    public boolean canDebit(BigDecimal amount) {
        return isActive() && amount != null && amount.signum() > 0 && balance.compareTo(amount) >= 0;
    }

    private void assertActive() {
        if (status != WalletStatus.ACTIVE)
            throw new ConflictException("Portefeuille non actif (" + status + ") : " + userId);
    }

    private void assertPositiveAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0)
            throw new IllegalArgumentException("Le montant doit être strictement positif");
    }

    /** Dépense (blocage de crédits ou ajustement négatif). RG2 : solde jamais négatif. */
    public void debit(BigDecimal amount) {
        assertActive();
        assertPositiveAmount(amount);
        if (balance.compareTo(amount) < 0)
            throw new InsufficientCreditsException("Solde insuffisant : " + balance + " disponible, " + amount + " requis");
        balance = balance.subtract(amount);
        totalSpent = totalSpent.add(amount);
    }

    /** Gain (transfert reçu, bonus, ajout admin). */
    public void credit(BigDecimal amount) {
        assertActive();
        assertPositiveAmount(amount);
        balance = balance.add(amount);
        totalEarned = totalEarned.add(amount);
    }

    /** Remboursement d'un blocage : restitue les crédits sauf si le portefeuille est clôturé. */
    public void refund(BigDecimal amount) {
        assertPositiveAmount(amount);
        if (status == WalletStatus.CLOSED)
            throw new ConflictException("Impossible de rembourser un portefeuille clôturé : " + userId);
        balance = balance.add(amount);
        totalSpent = totalSpent.subtract(amount).max(BigDecimal.ZERO);
    }

    public void freeze() {
        if (status == WalletStatus.CLOSED)
            throw new ConflictException("Un portefeuille clôturé ne peut pas être gelé");
        status = WalletStatus.FROZEN;
    }

    public void unfreeze() {
        if (status == WalletStatus.CLOSED)
            throw new ConflictException("Un portefeuille clôturé ne peut pas être réactivé");
        status = WalletStatus.ACTIVE;
    }

    public void close() {
        status = WalletStatus.CLOSED;
    }
}
