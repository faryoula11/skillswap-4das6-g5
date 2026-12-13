
package tn.esprit.exchangeservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "skill-service")
public interface SkillClient {

    @GetMapping("/api/skills/{id}")
    void verifySkillExists(@PathVariable("id") Long skillId);
}
