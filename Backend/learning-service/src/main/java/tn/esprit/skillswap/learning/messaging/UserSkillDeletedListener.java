package tn.esprit.skillswap.learning.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.esprit.skillswap.learning.service.CertificateService;

/**
 * Consommateur asynchrone : skill-service publie userskill.deleted quand un membre retire une competence
 * de son profil ; learning-service revoque alors ses certificats pour cette competence.
 */
@Component
@ConditionalOnProperty(name = "learning.rabbitmq.enabled", havingValue = "true")
public class UserSkillDeletedListener {

    private static final Logger log = LoggerFactory.getLogger(UserSkillDeletedListener.class);

    private final CertificateService certificates;

    public UserSkillDeletedListener(CertificateService certificates) {
        this.certificates = certificates;
    }

    @RabbitListener(queues = RabbitMQConfig.USERSKILL_DELETED_QUEUE)
    public void onUserSkillDeleted(UserSkillEvent event) {
        if (event.userId() == null || event.skillId() == null) {
            log.warn("userskill.deleted ignore (userId ou skillId manquant) : {}", event);
            return;
        }
        int revoked = certificates.revokeForRemovedSkill(event.userId(), event.skillId());
        log.info("userskill.deleted user={} skill={} : {} certificat(s) revoque(s)",
                event.userId(), event.skillId(), revoked);
    }
}
