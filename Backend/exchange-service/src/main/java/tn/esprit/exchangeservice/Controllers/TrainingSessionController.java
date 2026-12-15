
package tn.esprit.exchangeservice.Controllers;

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

@RestController
@RequestMapping("/api/training-sessions")
public class TrainingSessionController {

    private final TrainingSessionService sessionService;

    public TrainingSessionController(
            TrainingSessionService sessionService) {
        this.sessionService = sessionService;
    }

    // Programmer une séance
    @PostMapping
    public ResponseEntity<TrainingSessionResponse> schedule(
            @RequestBody ScheduleSessionRequest request,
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
    @PatchMapping("/{id}/reschedule")
    public TrainingSessionResponse reschedule(
            @PathVariable Long id,
            @RequestBody ScheduleSessionRequest request,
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
