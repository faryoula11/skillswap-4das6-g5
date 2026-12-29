package com.skillswap.forumservice.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.skillswap.forumservice.entity.ProcessedEvent;
import com.skillswap.forumservice.entity.SkillExpert;
import com.skillswap.forumservice.messaging.RoutingKeys;
import com.skillswap.forumservice.repository.ProcessedEventRepository;
import com.skillswap.forumservice.repository.SkillExpertRepository;

/**
 * R7 : tient à jour la liste locale des experts à partir des messages de skill-service.
 * Seules les compétences OFFERED (que le membre propose d'enseigner) font de lui un expert.
 * Idempotent : un message déjà traité (même eventId) est ignoré.
 */
@Service
@Transactional
public class ExpertService {

    private static final Logger log = LoggerFactory.getLogger(ExpertService.class);
    private static final String OFFERED = "OFFERED";

    private final SkillExpertRepository experts;
    private final ProcessedEventRepository processedEvents;

    public ExpertService(SkillExpertRepository experts, ProcessedEventRepository processedEvents) {
        this.experts = experts;
        this.processedEvents = processedEvents;
    }

    public void handleUserSkillEvent(String eventId, String routingKey, String userId, Long skillId, String type) {
        if (processedEvents.existsById(eventId)) {
            log.info("Événement {} déjà traité, ignoré.", eventId);
            return;
        }
        if (OFFERED.equalsIgnoreCase(type)) {
            if (RoutingKeys.USERSKILL_CREATED.equals(routingKey)) {
                if (!experts.existsByUserIdAndSkillId(userId, skillId)) {
                    experts.save(new SkillExpert(userId, skillId));
                    log.info("Membre {} devient expert de la compétence {}.", userId, skillId);
                }
            } else if (RoutingKeys.USERSKILL_DELETED.equals(routingKey)) {
                experts.deleteByUserIdAndSkillId(userId, skillId);
                log.info("Membre {} n'est plus expert de la compétence {}.", userId, skillId);
            }
        }
        processedEvents.save(new ProcessedEvent(eventId, routingKey));
    }

    @Transactional(readOnly = true)
    public boolean isExpert(String userId, Long skillId) {
        return experts.existsByUserIdAndSkillId(userId, skillId);
    }
}
