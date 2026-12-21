package com.skillswap.forumservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import com.skillswap.forumservice.dto.SkillDto;

/**
 * Appel synchrone vers skill-service (OpenFeign).
 * Sans "url", l'adresse est trouvée dans Eureka grâce au nom "skill-service".
 * Pour tester sans Eureka : app.skill-service.url=http://localhost:8082
 */
@FeignClient(name = "skill-service", url = "${app.skill-service.url:}", configuration = FeignConfig.class)
public interface SkillClient {

    @GetMapping("/api/skills/{id}")
    SkillDto getSkill(@PathVariable("id") Long id);
}
