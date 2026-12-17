package com.skillswap.skillservice.consumer;

import com.skillswap.skillservice.config.RabbitMQConfig;
import com.skillswap.skillservice.dto.ReviewEvent;
import com.skillswap.skillservice.model.ProcessedEvent;
import com.skillswap.skillservice.model.Skill;
import com.skillswap.skillservice.repository.ProcessedEventRepository;
import com.skillswap.skillservice.repository.SkillRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Consommateur RabbitMQ de skill-service (conforme au Dossier Technique - Tableau 16).
 * Écoute review.created et review.deleted sur la queue "skill.review.queue" (exchange skillswap.events)
 * et recalcule de manière idempotente la note moyenne (averageRating) et le compteur (ratingCount) de la compétence.
 */
@Component
public class ReviewEventListener {

    private static final Logger log = LoggerFactory.getLogger(ReviewEventListener.class);

    private final SkillRepository skillRepository;
    private final ProcessedEventRepository processedEventRepository;

    public ReviewEventListener(SkillRepository skillRepository,
                               ProcessedEventRepository processedEventRepository) {
        this.skillRepository = skillRepository;
        this.processedEventRepository = processedEventRepository;
    }

    @RabbitListener(queues = RabbitMQConfig.REVIEW_QUEUE)
    @Transactional
    public void handleReviewEvent(ReviewEvent event) {
        if (event == null || event.skillId() == null) {
            log.warn("Événement review ignoré (skillId manquant) : {}", event);
            return;
        }
        if (event.rating() < 1 || event.rating() > 5) {
            log.warn("Événement review ignoré (note hors bornes 1..5) : {}", event);
            return;
        }

        if (event.eventId() != null && !event.eventId().isBlank()
                && processedEventRepository.existsById(event.eventId())) {
            log.info("Événement review déjà traité (idempotence) : eventId={}", event.eventId());
            return;
        }

        Optional<Skill> skillOpt = skillRepository.findById(event.skillId());
        if (skillOpt.isEmpty()) {
            log.warn("Événement review ignoré : compétence introuvable skillId={}", event.skillId());
            return;
        }

        Skill skill = skillOpt.get();
        String eventType = event.eventType() != null ? event.eventType().trim().toLowerCase() : "";

        if ("review.created".equals(eventType)) {
            skill.applyReviewAdded(event.rating());
            skillRepository.save(skill);
            recordProcessed(event, "review.created");
            log.info("Note moyenne recalculée [review.created] : skill={} (id={}), avg={}, count={}",
                skill.getName(), skill.getId(), skill.getAverageRating(), skill.getRatingCount());
        } else if ("review.deleted".equals(eventType)) {
            skill.applyReviewDeleted(event.rating());
            skillRepository.save(skill);
            recordProcessed(event, "review.deleted");
            log.info("Note moyenne recalculée [review.deleted] : skill={} (id={}), avg={}, count={}",
                skill.getName(), skill.getId(), skill.getAverageRating(), skill.getRatingCount());
        } else {
            log.warn("Type d'événement review inconnu ignoré : {}", event.eventType());
        }
    }

    private void recordProcessed(ReviewEvent event, String normalizedType) {
        if (event.eventId() != null && !event.eventId().isBlank()) {
            processedEventRepository.save(new ProcessedEvent(event.eventId(), normalizedType));
        }
    }
}
