package tn.esprit.skillswap.learning.integration;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Client OpenFeign vers skill-service (nom Eureka). La lecture du catalogue est publique : pas de token. */
@FeignClient(name = "skill-service", path = "/api/skills")
public interface SkillClient {

    @GetMapping("/{id}")
    SkillView getById(@PathVariable("id") Long id);

    /** Seul champ utilise de la reponse de skill-service. */
    record SkillView(String name) {
    }
}
