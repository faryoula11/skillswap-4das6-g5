package tn.esprit.skillswap.learning.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Certificat de competence delivre par learning-service.
 * Conditions : tentative reussie, echange termine (exchange-service), avis laisse sur la seance (review-service).
 * Un seul certificat VALID par apprenant et par competence ; le code permet a n'importe qui de le verifier.
 */
@Entity
@Table(name = "certificate")
public class Certificate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Code public, ex. LRN-2026-7K3QXA. */
    @Column(nullable = false, unique = true, length = 20)
    private String code;

    /** Identifiant Keycloak (claim sub) de l'apprenant. */
    @Column(name = "learner_id", nullable = false, length = 100)
    private String learnerId;

    @Column(name = "skill_id", nullable = false)
    private Long skillId;

    @Column(nullable = false, length = 120)
    private String skillName;

    @Column(nullable = false)
    private Long attemptId;

    @Column(nullable = false)
    private Long exchangeId;

    @Column(nullable = false)
    private int score;

    /** Code du badge correspondant au score (BRONZE, SILVER, GOLD) ; null si aucun seuil n'est atteint. */
    @Column(length = 30)
    private String badgeCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CertificateStatus status = CertificateStatus.VALID;

    @Column(nullable = false)
    private Instant issuedAt = Instant.now();

    private Instant revokedAt;

    @Column(length = 255)
    private String revocationReason;

    public void revoke(String reason) {
        this.status = CertificateStatus.REVOKED;
        this.revokedAt = Instant.now();
        this.revocationReason = reason;
    }

    public boolean isValid() {
        return status == CertificateStatus.VALID;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLearnerId() { return learnerId; }
    public void setLearnerId(String learnerId) { this.learnerId = learnerId; }
    public Long getSkillId() { return skillId; }
    public void setSkillId(Long skillId) { this.skillId = skillId; }
    public String getSkillName() { return skillName; }
    public void setSkillName(String skillName) { this.skillName = skillName; }
    public Long getAttemptId() { return attemptId; }
    public void setAttemptId(Long attemptId) { this.attemptId = attemptId; }
    public Long getExchangeId() { return exchangeId; }
    public void setExchangeId(Long exchangeId) { this.exchangeId = exchangeId; }
    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }
    public String getBadgeCode() { return badgeCode; }
    public void setBadgeCode(String badgeCode) { this.badgeCode = badgeCode; }
    public CertificateStatus getStatus() { return status; }
    public Instant getIssuedAt() { return issuedAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public String getRevocationReason() { return revocationReason; }
}
