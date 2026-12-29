package tn.esprit.skillswap.learning.integration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Mode autonome (learning.skill.verify=false) : toute competence est acceptee. */
@Component
@ConditionalOnProperty(name = "learning.skill.verify", havingValue = "false", matchIfMissing = true)
public class NoopSkillGateway implements SkillGateway {

    @Override
    public boolean exists(Long skillId) {
        return true;
    }

    @Override
    public String name(Long skillId) {
        return "Competence " + skillId;
    }
}
