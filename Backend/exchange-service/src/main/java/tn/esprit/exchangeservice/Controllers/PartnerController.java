package tn.esprit.exchangeservice.Controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.exchangeservice.Services.ParticipantService;
import tn.esprit.exchangeservice.dto.PartnerResponse;

import java.util.List;

@Tag(name = "Partenaires")
@ApiResponse(responseCode = "401", description = "Jeton JWT absent, invalide ou expiré", content = @io.swagger.v3.oas.annotations.media.Content)
@RestController
@RequestMapping("/api/exchanges/partners")
public class PartnerController {

    private final ParticipantService participantService;

    public PartnerController(ParticipantService participantService) {
        this.participantService = participantService;
    }

    /** Noms connus des partenaires de l'utilisateur connecté, et d'eux seuls. */
    @Operation(summary = "Lister mes partenaires d’échange")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @GetMapping
    public List<PartnerResponse> getMyPartners(@AuthenticationPrincipal Jwt jwt) {
        return participantService.getPartners(jwt.getSubject());
    }
}
