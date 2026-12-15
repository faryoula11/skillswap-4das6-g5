package com.skillswap.recommendationservice.messaging;

import com.skillswap.recommendationservice.service.RecommendationGraphService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Consommateur RabbitMQ du domaine skill-service (Amal Jemli).
 * Écoute userskill.created et userskill.deleted sur "recommendation.userskill.queue"
 * et met à jour les nœuds (Member, Skill) et relations (OFFERS / WANTS) dans Neo4j de manière idempotente.
 */
@Component
public class UserSkillEventListener {

    private static final Logger log = LoggerFactory.getLogger(UserSkillEventListener.class);

    private final RecommendationGraphService graphService;
    private final Set<String> processedEventIds = ConcurrentHashMap.newKeySet();

    public UserSkillEventListener(RecommendationGraphService graphService) {
        this.graphService = graphService;
    }

    @RabbitListener(queues = RabbitMQConfig.USERSKILL_QUEUE)
    public void handleUserSkillEvent(UserSkillEvent event) {
        if (event == null || event.userId() == null || event.skillId() == null) {
            log.warn("Événement userskill ignoré (données incomplètes) : {}", event);
            return;
        }

        if (event.eventId() != null && !processedEventIds.add(event.eventId())) {
            log.info("Événement déjà traité (idempotence) : eventId={}", event.eventId());
            return;
        }

        String eventType = event.eventType() != null ? event.eventType().trim().toLowerCase() : "";

        if ("userskill.created".equals(eventType)) {
            if ("WANTED".equalsIgnoreCase(event.type())) {
                graphService.upsertUserSkillWanted(
                    event.userId(),
                    event.skillId(),
                    event.skillName(),
                    event.userSkillId(),
                    event.level()
                );
            } else {
                graphService.upsertUserSkillOffered(
                    event.userId(),
                    event.skillId(),
                    event.skillName(),
                    event.userSkillId(),
                    event.level()
                );
            }
            log.info("Graphe Neo4j mis à jour [userskill.created] : user={}, skill={} ({}), type={}",
                event.userId(), event.skillName(), event.skillId(), event.type());
        } else if ("userskill.deleted".equals(eventType)) {
            graphService.removeUserSkillRelation(event.userId(), event.skillId(), event.type());
            log.info("Graphe Neo4j mis à jour [userskill.deleted] : user={}, skillId={}, type={}",
                event.userId(), event.skillId(), event.type());
        } else {
            log.warn("Type d'événement userskill inconnu ignoré : {}", event.eventType());
        }
    }
}
