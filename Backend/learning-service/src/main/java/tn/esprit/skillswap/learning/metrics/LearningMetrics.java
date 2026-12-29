package tn.esprit.skillswap.learning.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tn.esprit.skillswap.learning.event.AttemptRecorded;
import tn.esprit.skillswap.learning.event.LearningEvent;
import tn.esprit.skillswap.learning.model.CertificateStatus;
import tn.esprit.skillswap.learning.model.QuizStatus;
import tn.esprit.skillswap.learning.repository.CertificateRepository;
import tn.esprit.skillswap.learning.repository.QuizRepository;

/**
 * Metriques metier lues par Prometheus sur /actuator/prometheus.
 * - Counter : ne fait qu'augmenter (tentatives, badges, certificats delivres / revoques), compte apres le commit.
 * - Gauge : valeur actuelle, lue dans la base a chaque passage de Prometheus.
 */
@Component
public class LearningMetrics {

    private final Counter passed;
    private final Counter failed;
    private final Counter badges;
    private final Counter issued;
    private final Counter revoked;

    public LearningMetrics(MeterRegistry registry, QuizRepository quizzes, CertificateRepository certificates) {
        passed = attempts(registry, "passed");
        failed = attempts(registry, "failed");
        badges = Counter.builder("learning.badges.awarded")
                .description("Badges attribues").register(registry);
        issued = Counter.builder("learning.certificates.issued")
                .description("Certificats delivres").register(registry);
        revoked = Counter.builder("learning.certificates.revoked")
                .description("Certificats revoques").register(registry);
        Gauge.builder("learning.quizzes.published", quizzes, r -> r.countByStatus(QuizStatus.PUBLISHED))
                .description("Quiz publies actuellement").register(registry);
        Gauge.builder("learning.certificates.valid", certificates, r -> r.countByStatus(CertificateStatus.VALID))
                .description("Certificats valides actuellement").register(registry);
    }

    private static Counter attempts(MeterRegistry registry, String result) {
        return Counter.builder("learning.attempts")
                .description("Tentatives de quiz").tag("result", result).register(registry);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAttempt(AttemptRecorded event) {
        (event.passed() ? passed : failed).increment();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onLearningEvent(LearningEvent event) {
        switch (event.routingKey()) {
            case "badge.awarded" -> badges.increment();
            case "certificate.issued" -> issued.increment();
            case "certificate.revoked" -> revoked.increment();
            default -> { }
        }
    }
}
