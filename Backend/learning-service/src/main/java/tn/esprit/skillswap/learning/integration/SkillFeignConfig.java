package tn.esprit.skillswap.learning.integration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

/** Le client Feign n'est cree que si learning.skill.verify=true ; sinon c'est NoopSkillGateway qui repond. */
@Configuration
@ConditionalOnProperty(name = "learning.skill.verify", havingValue = "true")
@EnableFeignClients(clients = SkillClient.class)
public class SkillFeignConfig {
}
