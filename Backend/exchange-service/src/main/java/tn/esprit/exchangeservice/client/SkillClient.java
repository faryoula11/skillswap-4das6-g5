package tn.esprit.exchangeservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.exchangeservice.dto.SkillDetailsResponse;

@FeignClient(name = "skill-service")
public interface SkillClient {

    @GetMapping("/api/skills/{id}")
    void verifySkillExists(
            @PathVariable("id") Long skillId
    );

    @GetMapping("/api/skills/{id}")
    SkillDetailsResponse getSkillById(
            @PathVariable("id") Long skillId
    );
}