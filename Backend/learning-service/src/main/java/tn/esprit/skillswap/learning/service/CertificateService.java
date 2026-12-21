package tn.esprit.skillswap.learning.service;

import java.security.SecureRandom;
import java.time.Year;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.skillswap.learning.dto.CertificateResponse;
import tn.esprit.skillswap.learning.dto.CertificateVerification;
import tn.esprit.skillswap.learning.event.LearningEvent;
import tn.esprit.skillswap.learning.exception.BusinessRuleException;
import tn.esprit.skillswap.learning.exception.DuplicateResourceException;
import tn.esprit.skillswap.learning.exception.ForbiddenException;
import tn.esprit.skillswap.learning.exception.ResourceNotFoundException;
import tn.esprit.skillswap.learning.integration.ExchangeGateway;
import tn.esprit.skillswap.learning.integration.ReviewGateway;
import tn.esprit.skillswap.learning.integration.SkillGateway;
import tn.esprit.skillswap.learning.model.Attempt;
import tn.esprit.skillswap.learning.model.Badge;
import tn.esprit.skillswap.learning.model.Certificate;
import tn.esprit.skillswap.learning.model.CertificateStatus;
import tn.esprit.skillswap.learning.repository.AttemptRepository;
import tn.esprit.skillswap.learning.repository.BadgeRepository;
import tn.esprit.skillswap.learning.repository.CertificateRepository;

/**
 * Certificats de competence.
 * Delivrance (synchrone, plusieurs services) : tentative reussie (local) + echange termine (exchange-service)
 * + avis laisse sur la seance (review-service) + nom de la competence (skill-service).
 * Evenements (asynchrones) : certificate.issued, certificate.revoked ; revocation sur userskill.deleted.
 */
@Service
public class CertificateService {

    static final String REASON_SKILL_REMOVED = "Competence retiree du profil (skill-service)";

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final CertificateRepository certificates;
    private final AttemptRepository attempts;
    private final BadgeRepository badges;
    private final ExchangeGateway exchangeGateway;
    private final ReviewGateway reviewGateway;
    private final SkillGateway skillGateway;
    private final ApplicationEventPublisher events;

    public CertificateService(CertificateRepository certificates,
                              AttemptRepository attempts,
                              BadgeRepository badges,
                              ExchangeGateway exchangeGateway,
                              ReviewGateway reviewGateway,
                              SkillGateway skillGateway,
                              ApplicationEventPublisher events) {
        this.certificates = certificates;
        this.attempts = attempts;
        this.badges = badges;
        this.exchangeGateway = exchangeGateway;
        this.reviewGateway = reviewGateway;
        this.skillGateway = skillGateway;
        this.events = events;
    }

    @Transactional
    public CertificateResponse issue(Long attemptId, String learnerId) {
        Attempt attempt = attempts.findById(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Tentative " + attemptId + " introuvable"));
        if (!attempt.getLearnerId().equals(learnerId)) {
            throw new ForbiddenException("Cette tentative ne vous appartient pas.");
        }
        if (!attempt.isPassed()) {
            throw new BusinessRuleException("Cette tentative n'est pas reussie : score "
                    + attempt.getScore() + " %, seuil " + attempt.getQuiz().getPassingScore() + " %.");
        }
        Long skillId = attempt.getQuiz().getSkillId();
        if (certificates.existsByLearnerIdAndSkillIdAndStatus(learnerId, skillId, CertificateStatus.VALID)) {
            throw new DuplicateResourceException("skillId", "Vous avez deja un certificat valide pour cette competence.");
        }
        Long exchangeId = attempt.getExchangeId();
        if (exchangeId == null) {
            throw new BusinessRuleException("Un certificat demande une tentative liee a un echange (exchangeId).");
        }
        // appels synchrones vers les autres services
        if (!exchangeGateway.isCompletedByLearner(exchangeId, learnerId, skillId)) {
            throw new BusinessRuleException(
                    "L'echange " + exchangeId + " n'est pas termine, ne porte pas sur cette competence ou vous n'en etes pas l'apprenant.");
        }
        if (!reviewGateway.hasReviewed(exchangeId, learnerId)) {
            throw new BusinessRuleException(
                    "Laissez d'abord un avis sur la seance de l'echange " + exchangeId + " pour obtenir le certificat.");
        }
        if (!skillGateway.exists(skillId)) {
            throw new ResourceNotFoundException("Competence " + skillId + " introuvable");
        }

        Certificate certificate = new Certificate();
        certificate.setCode(newCode());
        certificate.setLearnerId(learnerId);
        certificate.setSkillId(skillId);
        certificate.setSkillName(skillGateway.name(skillId));
        certificate.setAttemptId(attempt.getId());
        certificate.setExchangeId(exchangeId);
        certificate.setScore(attempt.getScore());
        certificate.setBadgeCode(badges.findFirstByMinScoreLessThanEqualOrderByMinScoreDesc(attempt.getScore())
                .map(Badge::getCode).orElse(null));
        certificates.save(certificate);

        Map<String, Object> payload = basePayload(certificate);
        payload.put("exchangeId", exchangeId);
        payload.put("score", certificate.getScore());
        payload.put("badge", certificate.getBadgeCode());
        payload.put("issuedAt", certificate.getIssuedAt().toString());
        events.publishEvent(LearningEvent.of("certificate.issued", payload));
        return Mappers.toResponse(certificate);
    }

    @Transactional(readOnly = true)
    public List<CertificateResponse> mine(String learnerId) {
        return certificates.findByLearnerIdOrderByIssuedAtDesc(learnerId).stream().map(Mappers::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public CertificateResponse get(Long id, String userId, boolean admin) {
        Certificate certificate = find(id);
        if (!admin && !certificate.getLearnerId().equals(userId)) {
            throw new ForbiddenException("Ce certificat ne vous appartient pas.");
        }
        return Mappers.toResponse(certificate);
    }

    @Transactional(readOnly = true)
    public List<CertificateResponse> all(boolean admin) {
        if (!admin) {
            throw new ForbiddenException("Action reservee au role ADMIN.");
        }
        return certificates.findAllByOrderByIssuedAtDesc().stream().map(Mappers::toResponse).toList();
    }

    /** Verification publique : n'importe qui (entreprise, formateur) peut controler un code. */
    @Transactional(readOnly = true)
    public CertificateVerification verify(String code) {
        Certificate c = certificates.findByCode(code.trim().toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("Certificat " + code + " introuvable"));
        return new CertificateVerification(c.getCode(), c.isValid(), c.getStatus(), c.getSkillId(), c.getSkillName(),
                c.getScore(), c.getBadgeCode(), c.getIssuedAt(), c.getRevokedAt());
    }

    @Transactional
    public CertificateResponse revoke(Long id, String reason, boolean admin) {
        if (!admin) {
            throw new ForbiddenException("Action reservee au role ADMIN.");
        }
        Certificate certificate = find(id);
        if (!certificate.isValid()) {
            throw new BusinessRuleException("Ce certificat est deja revoque.");
        }
        revokeAndPublish(certificate, reason.trim());
        return Mappers.toResponse(certificate);
    }

    /**
     * Consommateur de userskill.deleted (skill-service) : la competence est retiree du profil,
     * ses certificats valides sont revoques. Idempotent : un second message ne change plus rien.
     * @return nombre de certificats revoques
     */
    @Transactional
    public int revokeForRemovedSkill(String learnerId, Long skillId) {
        List<Certificate> valid = certificates.findByLearnerIdAndSkillIdAndStatus(
                learnerId, skillId, CertificateStatus.VALID);
        valid.forEach(c -> revokeAndPublish(c, REASON_SKILL_REMOVED));
        return valid.size();
    }

    private void revokeAndPublish(Certificate certificate, String reason) {
        certificate.revoke(reason);
        Map<String, Object> payload = basePayload(certificate);
        payload.put("reason", reason);
        events.publishEvent(LearningEvent.of("certificate.revoked", payload));
    }

    private Certificate find(Long id) {
        return certificates.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Certificat " + id + " introuvable"));
    }

    private static Map<String, Object> basePayload(Certificate c) {
        // HashMap : le badge peut etre null (Map.of refuse les null)
        Map<String, Object> payload = new HashMap<>();
        payload.put("certificateCode", c.getCode());
        payload.put("learnerId", c.getLearnerId());
        payload.put("skillId", c.getSkillId());
        return payload;
    }

    private String newCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder("LRN-").append(Year.now().getValue()).append('-');
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            }
            code = sb.toString();
        } while (certificates.existsByCode(code));
        return code;
    }
}
