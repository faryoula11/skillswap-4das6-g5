package com.skillswap.forumservice.monitoring;

import com.skillswap.forumservice.entity.ReportStatus;
import com.skillswap.forumservice.repository.ReportRepository;
import com.skillswap.forumservice.repository.TopicRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Indicateurs métier du forum, exposés à Prometheus sur /actuator/prometheus puis affichés dans Grafana.
 *
 * Compteurs (ne font que monter) : sujets créés, réponses publiées, meilleures réponses choisies, signalements.
 * Jauges (valeur lue à chaque collecte) : sujets sans réponse et signalements en attente de modération.
 */
@Component
public class ForumMetrics {

    private final Counter topicsCreated;
    private final Counter answersCreated;
    private final Counter bestAnswers;
    private final Counter reportsCreated;

    public ForumMetrics(MeterRegistry registry, TopicRepository topics, ReportRepository reports) {
        this.topicsCreated = Counter.builder("forum.topics.created")
                .description("Sujets publiés sur le forum").register(registry);
        this.answersCreated = Counter.builder("forum.answers.created")
                .description("Réponses publiées").register(registry);
        this.bestAnswers = Counter.builder("forum.answers.accepted")
                .description("Réponses choisies comme meilleure réponse").register(registry);
        this.reportsCreated = Counter.builder("forum.reports.created")
                .description("Contenus signalés").register(registry);

        Gauge.builder("forum.topics.unanswered", topics, repo -> repo.countByAnswerCount(0))
                .description("Sujets qui attendent encore une réponse").register(registry);
        Gauge.builder("forum.reports.pending", reports, repo -> repo.countByStatus(ReportStatus.PENDING))
                .description("Signalements en attente de modération").register(registry);
    }

    public void topicCreated() {
        topicsCreated.increment();
    }

    public void answerCreated() {
        answersCreated.increment();
    }

    public void answerAccepted() {
        bestAnswers.increment();
    }

    public void reportCreated() {
        reportsCreated.increment();
    }
}
