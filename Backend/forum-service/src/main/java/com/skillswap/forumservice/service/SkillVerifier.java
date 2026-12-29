package com.skillswap.forumservice.service;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.skillswap.forumservice.client.SkillClient;
import com.skillswap.forumservice.dto.SkillDto;
import com.skillswap.forumservice.exception.NotFoundException;
import com.skillswap.forumservice.exception.ServiceUnavailableException;

/**
 * Vérifie qu'une compétence existe en appelant skill-service (synchrone).
 * - 404 de skill-service : la compétence n'existe pas -> 404 pour le client.
 * - pas de réponse dans les 2 s, ou erreur 5xx : 503, et rien n'est créé.
 * app.skill-check.enabled=false permet de tester le forum seul, sans skill-service.
 */
@Service
public class SkillVerifier {

    private static final Logger log = LoggerFactory.getLogger(SkillVerifier.class);

    private final SkillClient skillClient;
    private final boolean enabled;

    public SkillVerifier(SkillClient skillClient, @Value("${app.skill-check.enabled:true}") boolean enabled) {
        this.skillClient = skillClient;
        this.enabled = enabled;
    }

    /**
     * Vérifie que la compétence existe et renvoie son nom (pour l'affichage dans le forum).
     * Renvoie null si la vérification est désactivée.
     */
    public String verifyExists(Long skillId) {
        if (!enabled) {
            return null;
        }
        try {
            SkillDto skill = skillClient.getSkill(skillId);
            return skill == null ? null : skill.name();
        } catch (FeignException.NotFound e) {
            throw new NotFoundException("La compétence " + skillId + " n'existe pas.");
        } catch (FeignException e) {
            log.warn("skill-service indisponible : {}", e.getMessage());
            throw new ServiceUnavailableException("skill-service ne répond pas, réessayez plus tard.", e);
        } catch (RuntimeException e) {
            // Par exemple : aucune instance de skill-service trouvée dans Eureka.
            log.warn("Appel à skill-service impossible : {}", e.getMessage());
            throw new ServiceUnavailableException("skill-service ne répond pas, réessayez plus tard.", e);
        }
    }
}
