package tn.esprit.exchangeservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import tn.esprit.exchangeservice.dto.SkillDetailsResponse;
import tn.esprit.exchangeservice.dto.SkillOfferPage;

@FeignClient(name = "skill-service")
public interface SkillClient {

    // Authentification obligatoire : le JWT de l'utilisateur est transmis
    @GetMapping("/api/user-skills?type=OFFERED")
    SkillOfferPage findOffers(
            @RequestHeader("Authorization") String authorization,
            @RequestParam("userId") String teacherId,
            @RequestParam("skillId") Long skillId
    );

    @GetMapping("/api/skills/{id}")
    SkillDetailsResponse getSkillById(
            @PathVariable("id") Long skillId
    );
}