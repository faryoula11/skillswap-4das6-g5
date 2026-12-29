
package tn.esprit.exchangeservice.Controllers;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.ProblemDetail;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.dto.CreateExchangeRequest;
import tn.esprit.exchangeservice.dto.ExchangeResponse;
import tn.esprit.exchangeservice.Services.ExchangeService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import tn.esprit.exchangeservice.dto.CreateSecureExchangeRequest;
import tn.esprit.exchangeservice.dto.ExchangeStatisticsResponse;


import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

import org.springframework.data.domain.Page;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import java.util.List;
import java.util.Map;

@Tag(name = "Échanges")
@ApiResponse(responseCode = "401", description = "Jeton JWT absent, invalide ou expiré", content = @io.swagger.v3.oas.annotations.media.Content)
@RestController
@RequestMapping("/api/exchanges")
public class ExchangeController {

    private final ExchangeService exchangeService;

    public ExchangeController(ExchangeService exchangeService) {
        this.exchangeService = exchangeService;
    }


    private ExchangeResponse toResponse(Exchange exchange) {
        return new ExchangeResponse(
                exchange.getId(),
                exchange.getRequesterId(),
                exchange.getReceiverId(),
                exchange.getSkillId(),
                exchange.getStatus(),
                exchange.getCreatedAt(),
                exchange.getCompletedAt(),
                exchange.getRequesterKeycloakId(),
                exchange.getReceiverKeycloakId()
        );
    }

    @Operation(summary = "Créer une demande pour une compétence proposée par le destinataire")
    @ApiResponse(responseCode = "201", description = "Création réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Données ou paramètres invalides",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Service des compétences indisponible",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping
    public ResponseEntity<ExchangeResponse> create(
            @Valid @RequestBody CreateSecureExchangeRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        Exchange exchange = exchangeService.createSecureExchange(
                jwt.getSubject(),
                request.getReceiverKeycloakId(),
                request.getSkillId(),
                "Bearer " + jwt.getTokenValue()
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(toResponse(exchange));
    }


    @Operation(summary = "Consulter un échange auquel je participe")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/{id}")
    public ExchangeResponse getById(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return toResponse(
                exchangeService.getSecureExchangeById(
                        id,
                        jwt.getSubject()
                )
        );
    }



    @Operation(summary = "Lister mes échanges")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @GetMapping("/my")
    public List<ExchangeResponse> getMyExchanges(
            @AuthenticationPrincipal Jwt jwt) {

        return exchangeService
                .getMySecureExchanges(jwt.getSubject())
                .stream()
                .map(this::toResponse)
                .toList();
    }


    @Operation(summary = "Accepter la demande et réserver les crédits")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "402", description = "Crédits insuffisants",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Service des crédits indisponible",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PatchMapping("/{id}/accept")
    public ExchangeResponse accept(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return toResponse(
                exchangeService.acceptSecureExchange(
                        id,
                        jwt.getSubject(),
                        "Bearer " + jwt.getTokenValue()
                )
        );
    }



    @Operation(summary = "Refuser une demande reçue")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PatchMapping("/{id}/reject")
    public ExchangeResponse reject(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return toResponse(
                exchangeService.rejectSecureExchange(
                        id,
                        jwt.getSubject()
                )
        );
    }



    @Operation(summary = "Annuler un échange")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PatchMapping("/{id}/cancel")
    public ExchangeResponse cancel(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return toResponse(
                exchangeService.cancelSecureExchange(
                        id,
                        jwt.getSubject()
                )
        );
    }

    @Operation(summary = "Finaliser un échange")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Ressource introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Doublon ou état incompatible avec cette opération",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PatchMapping("/{id}/complete")
    public ExchangeResponse complete(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return toResponse(
                exchangeService.completeSecureExchange(
                        id,
                        jwt.getSubject()
                )
        );
    }


    @Operation(summary = "Consulter mes statistiques")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/statistics/my")
    public ExchangeStatisticsResponse getMyStatistics(
            @AuthenticationPrincipal Jwt jwt) {

        return exchangeService.getMyStatistics(
                jwt.getSubject()
        );
    }



    @Operation(summary = "Filtrer mon historique par statut et dates (page à partir de 0, taille de 1 à 100)")
    @ApiResponse(responseCode = "200", description = "Opération réussie",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Données ou paramètres invalides",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Action interdite à cet utilisateur",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/history")
    public Page<ExchangeResponse> getMyHistory(
            @AuthenticationPrincipal Jwt jwt,

            @RequestParam(required = false)
            ExchangeStatus status,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate startDate,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate endDate,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "10")
            int size) {

        return exchangeService.getMyExchangeHistory(
                jwt.getSubject(),
                status,
                startDate,
                endDate,
                page,
                size
        ).map(this::toResponse);
    }

    @Operation(summary = "Compter les échanges par statut pour toute la plateforme (ADMIN)")
    @ApiResponse(responseCode = "200", description = "Nombre par statut, y compris les statuts sans échange",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Rôle Keycloak ADMIN requis", content = @Content)
    @GetMapping("/admin/statistics")
    public Map<ExchangeStatus, Long> getGlobalStatistics() {
        return exchangeService.getGlobalStatistics();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Retirer un échange de mon historique",
            description = "Échange terminé, refusé ou annulé uniquement. Le partenaire conserve son historique. "
                    + "Les statistiques et les transactions de crédits restent inchangées.")
    @ApiResponse(responseCode = "204", description = "Échange retiré ou déjà retiré", content = @Content)
    @ApiResponse(responseCode = "403", description = "Utilisateur non participant",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Échange introuvable",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Échange encore actif",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<Void> removeFromHistory(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        exchangeService.removeFromHistory(id, jwt.getSubject());
        return ResponseEntity.noContent().build();
    }
}
