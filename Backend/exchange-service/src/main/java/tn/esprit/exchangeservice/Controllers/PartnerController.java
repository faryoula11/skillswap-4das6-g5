package tn.esprit.exchangeservice.Controllers;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.exchangeservice.Services.ParticipantService;
import tn.esprit.exchangeservice.dto.PartnerResponse;

import java.util.List;

@RestController
@RequestMapping("/api/exchanges/partners")
public class PartnerController {

    private final ParticipantService participantService;

    public PartnerController(ParticipantService participantService) {
        this.participantService = participantService;
    }

    /** Noms connus des partenaires de l'utilisateur connecté, et d'eux seuls. */
    @GetMapping
    public List<PartnerResponse> getMyPartners(@AuthenticationPrincipal Jwt jwt) {
        return participantService.getPartners(jwt.getSubject());
    }
}
