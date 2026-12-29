
package tn.esprit.exchangeservice.Controllers;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.ProblemDetail;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import tn.esprit.exchangeservice.Entities.TrainingSession;
import tn.esprit.exchangeservice.dto.ScheduleSessionRequest;
import tn.esprit.exchangeservice.dto.TrainingSessionResponse;
import tn.esprit.exchangeservice.Services.TrainingSessionService;

import java.util.List;

@Tag(name = "Séances")
@ApiResponse(responseCode = "401", description = "Jeton JWT absent, invalide ou expiré", content = @io.swagger.v3.oas.annotations.media.Content)
@RestController
@RequestMapping("/api/training-sessions")
public class TrainingSessionController {

    private final TrainingSessionService sessionService;

    public TrainingSessionController(
            TrainingSessionService sessionService) {
        this.sessionService = sessionService;
    }

    // Programmer une séance
    @Operation(summary = "Planifier une séance pour un échange accepté (exchangeId obligatoire)")
    @ApiResponse(responseCode = "201", description = "Création réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Données ou paramètres invalides",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping
    public ResponseEntity<TrainingSessionResponse> schedule(
            @Validated(ScheduleSessionRequest.Creation.class) @RequestBody ScheduleSessionRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        TrainingSession session = sessionService.scheduleSessionSecure(
                request.getExchangeId(),
                request.getScheduledAt(),
                request.getDurationMinutes(),
                jwt.getSubject()
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(new TrainingSessionResponse(session));
    }

    // Consulter une séance
    @Operation(summary = "Consulter une séance")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/{id}")
    public TrainingSessionResponse getById(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return new TrainingSessionResponse(
                sessionService.getSessionByIdSecure(
                        id, jwt.getSubject()
                )
        );
    }

    // Consulter les séances d'un échange
    @Operation(summary = "Lister les séances d’un échange")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/exchange/{exchangeId}")
    public List<TrainingSessionResponse> getByExchange(
            @PathVariable Long exchangeId,
            @AuthenticationPrincipal Jwt jwt) {

        return sessionService
                .getSessionsByExchangeIdSecure(
                        exchangeId, jwt.getSubject()
                )
                .stream()
                .map(TrainingSessionResponse::new)
                .toList();
    }

    // Générer un lien Jitsi
    @Operation(summary = "Générer le lien de réunion")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/{id}/meeting-link")
    public TrainingSessionResponse generateMeetingLink(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return new TrainingSessionResponse(
                sessionService.generateMeetingLinkSecure(
                        id, jwt.getSubject()
                )
        );
    }

    // Démarrer une séance
    @Operation(summary = "Démarrer une séance")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PatchMapping("/{id}/start")
    public TrainingSessionResponse startSession(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return new TrainingSessionResponse(
                sessionService.startSessionSecure(
                        id, jwt.getSubject()
                )
        );
    }

    // Reprogrammer une séance
    @Operation(summary = "Reprogrammer une séance avec scheduledAt et durationMinutes (exchangeId ignoré)")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Données ou paramètres invalides",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PatchMapping("/{id}/reschedule")
    public TrainingSessionResponse reschedule(
            @PathVariable Long id,
            @Valid @RequestBody ScheduleSessionRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        return new TrainingSessionResponse(
                sessionService.rescheduleSessionSecure(
                        id,
                        request.getScheduledAt(),
                        request.getDurationMinutes(),
                        jwt.getSubject()
                )
        );
    }

    // Terminer une séance
    @Operation(summary = "Terminer une séance")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PatchMapping("/{id}/finish")
    public TrainingSessionResponse finishSession(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return new TrainingSessionResponse(
                sessionService.finishSessionSecure(
                        id, jwt.getSubject()
                )
        );
    }

    // Confirmer une séance avec Keycloak
    @Operation(summary = "Confirmer la réalisation de la séance")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PatchMapping("/{id}/confirm")
    public TrainingSessionResponse confirmSession(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return new TrainingSessionResponse(
                sessionService.confirmSessionSecure(
                        id, jwt.getSubject()
                )
        );
    }
}
