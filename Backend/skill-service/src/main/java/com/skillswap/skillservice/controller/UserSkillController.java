package com.skillswap.skillservice.controller;

import com.skillswap.skillservice.dto.EndorsementRequest;
import com.skillswap.skillservice.dto.EndorsementSummaryResponse;
import com.skillswap.skillservice.dto.PageResponse;
import com.skillswap.skillservice.dto.StaleSkillsReportResponse;
import com.skillswap.skillservice.dto.SwapMatchingResponse;
import com.skillswap.skillservice.dto.SwapSimulationResponse;
import com.skillswap.skillservice.dto.TopMentorResponse;
import com.skillswap.skillservice.dto.UserSkillRequest;
import com.skillswap.skillservice.dto.UserSkillResponse;
import com.skillswap.skillservice.model.SkillLevel;
import com.skillswap.skillservice.model.SkillType;
import com.skillswap.skillservice.model.UserSkill;
import com.skillswap.skillservice.security.SecurityContextHelper;
import com.skillswap.skillservice.service.EndorsementService;
import com.skillswap.skillservice.service.StaleSkillService;
import com.skillswap.skillservice.service.SwapMatchingService;
import com.skillswap.skillservice.service.UserSkillService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/user-skills")
@Tag(name = "Compétences des Membres", description = "Déclaration, recherche et gestion des compétences offertes ou recherchées par les membres")
public class UserSkillController {

    private final UserSkillService userSkillService;
    private final SwapMatchingService swapMatchingService;
    private final EndorsementService endorsementService;
    private final StaleSkillService staleSkillService;
    private final SecurityContextHelper securityHelper;

    public UserSkillController(UserSkillService userSkillService,
                               SwapMatchingService swapMatchingService,
                               EndorsementService endorsementService,
                               StaleSkillService staleSkillService,
                               SecurityContextHelper securityHelper) {
        this.userSkillService = userSkillService;
        this.swapMatchingService = swapMatchingService;
        this.endorsementService = endorsementService;
        this.staleSkillService = staleSkillService;
        this.securityHelper = securityHelper;
    }

    @PostMapping
    @Operation(
        summary = "Déclarer une compétence",
        description = "Associe une compétence du catalogue au profil de l'utilisateur connecté (claim sub du JWT Keycloak). " +
                      "Si la compétence a été précédemment désactivée (soft delete), elle est réactivée proprement."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Compétence déclarée ou réactivée avec succès"),
        @ApiResponse(responseCode = "400", description = "Données invalides"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide"),
        @ApiResponse(responseCode = "404", description = "Compétence introuvable dans le catalogue"),
        @ApiResponse(responseCode = "409", description = "Compétence déjà active pour ce type")
    })
    public ResponseEntity<UserSkillResponse> declareSkill(@Valid @RequestBody UserSkillRequest request,
                                                          HttpServletRequest httpRequest) {
        String userId = securityHelper.getUserId(httpRequest);
        UserSkillResponse response = userSkillService.declareUserSkill(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/me")
    @Operation(summary = "Consulter mes compétences déclarées", description = "Renvoie la liste des compétences actives de l'utilisateur connecté.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Liste des compétences du membre"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide")
    })
    public ResponseEntity<List<UserSkillResponse>> getMySkills(HttpServletRequest httpRequest) {
        String userId = securityHelper.getUserId(httpRequest);
        return ResponseEntity.ok(userSkillService.getMySkills(userId));
    }

    @GetMapping("/{id}")
    @Operation(
        summary = "Consulter une compétence par son identifiant",
        description = "Endpoint clé appelé notamment par exchange-service via OpenFeign avant de valider un échange. " +
                      "Renvoie l'état complet (userId, skillId, type, level, active)."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Compétence trouvée"),
        @ApiResponse(responseCode = "404", description = "Déclaration introuvable")
    })
    public ResponseEntity<UserSkillResponse> getUserSkillById(@PathVariable Long id) {
        return ResponseEntity.ok(userSkillService.getUserSkillById(id));
    }

    @GetMapping
    @Operation(
        summary = "Rechercher parmi les compétences des membres (paginé)",
        description = "Permet de répondre à 'qui enseigne telle compétence ?' (skillId) ou de voir les compétences d'un membre (userId) filtrées par type (OFFERED/WANTED)."
    )
    @ApiResponse(responseCode = "200", description = "Page de résultats retournée avec succès")
    public ResponseEntity<PageResponse<UserSkillResponse>> searchUserSkills(
        @Parameter(description = "Filtrer par identifiant utilisateur (optionnel)")
        @RequestParam(required = false) String userId,

        @Parameter(description = "Filtrer par compétence (ex: qui enseigne Java ?)")
        @RequestParam(required = false) Long skillId,

        @Parameter(description = "Filtrer par type : OFFERED ou WANTED (optionnel)")
        @RequestParam(required = false) SkillType type,

        @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
        HttpServletRequest httpRequest
    ) {
        String currentUserId = securityHelper.getOptionalUserId(httpRequest);
        return ResponseEntity.ok(userSkillService.searchUserSkills(userId, skillId, type, pageable, currentUserId));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une compétence déclarée", description = "Réservé au propriétaire de la compétence.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Compétence mise à jour"),
        @ApiResponse(responseCode = "400", description = "Données invalides"),
        @ApiResponse(responseCode = "403", description = "Accès refusé - Propriétaire uniquement"),
        @ApiResponse(responseCode = "404", description = "Compétence introuvable ou inactive")
    })
    public ResponseEntity<UserSkillResponse> updateUserSkill(@PathVariable Long id,
                                                             @Valid @RequestBody UserSkillRequest request,
                                                             HttpServletRequest httpRequest) {
        UserSkill existing = userSkillService.findUserSkillOrThrow(id);
        securityHelper.requireOwnerOrAdmin(httpRequest, existing.getUserId());
        return ResponseEntity.ok(userSkillService.updateUserSkill(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(
        summary = "Désactiver une compétence (Suppression logique / Soft delete)",
        description = "Passe le statut à active = false sans supprimer la ligne en base. " +
                      "Préserve ainsi l'historique des échanges dans exchange-service."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Compétence désactivée avec succès"),
        @ApiResponse(responseCode = "403", description = "Accès refusé - Propriétaire ou ADMIN uniquement"),
        @ApiResponse(responseCode = "404", description = "Compétence introuvable")
    })
    public ResponseEntity<Void> deleteUserSkill(@PathVariable Long id, HttpServletRequest httpRequest) {
        UserSkill existing = userSkillService.findUserSkillOrThrow(id);
        securityHelper.requireOwnerOrAdmin(httpRequest, existing.getUserId());
        userSkillService.deactivateUserSkill(id);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // Fonctionnalités avancées : Cercles d'échange 2-Way & 3-Way + Endorsements
    // =========================================================================

    @GetMapping("/swap-circles")
    @Operation(
        summary = "Trouver mes matchs mutuels (A ↔ B) et cercles d'échange triangulaires (A → B → C → A)",
        description = "Exécute une recherche de cycles dans le graphe des compétences OFFERED/WANTED pour proposer " +
                      "des matchs directs mutuels et des chaînes d'échange à 3 membres avec score de compatibilité."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Matchs et cercles d'échange calculés avec succès"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide")
    })
    public ResponseEntity<SwapMatchingResponse> getMySwapCircles(
        @Parameter(description = "Nombre maximum de résultats par catégorie (1 à 30)", example = "10")
        @RequestParam(defaultValue = "10") int maxCircles,
        HttpServletRequest httpRequest
    ) {
        String userId = securityHelper.getUserId(httpRequest);
        return ResponseEntity.ok(swapMatchingService.findSwapCirclesForUser(userId, maxCircles));
    }

    @GetMapping("/swap-circles/simulate")
    @Operation(
        summary = "Simulateur What-If : prévisualiser les cercles débloqués par l'ajout d'une compétence",
        description = "Exécute une simulation en lecture seule sur le graphe OFFERED/WANTED pour calculer combien de nouveaux " +
                      "matchs 2-Way et cercles triangulaires 3-Way seraient débloqués avant d'enregistrer la compétence en base."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Simulation What-If calculée avec succès"),
        @ApiResponse(responseCode = "400", description = "Paramètres invalides"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide"),
        @ApiResponse(responseCode = "404", description = "Compétence introuvable dans le catalogue")
    })
    public ResponseEntity<SwapSimulationResponse> simulateSwapCircles(
        @Parameter(description = "Identifiant de la compétence à simuler", example = "4")
        @RequestParam Long skillId,
        @Parameter(description = "Type simulé : OFFERED ou WANTED", example = "WANTED")
        @RequestParam SkillType type,
        @Parameter(description = "Niveau simulé (BEGINNER, INTERMEDIATE, EXPERT)", example = "INTERMEDIATE")
        @RequestParam(defaultValue = "INTERMEDIATE") SkillLevel level,
        @Parameter(description = "Nombre maximum de nouveaux cercles renvoyés (1 à 20)", example = "10")
        @RequestParam(defaultValue = "10") int maxCircles,
        HttpServletRequest httpRequest
    ) {
        String userId = securityHelper.getUserId(httpRequest);
        return ResponseEntity.ok(swapMatchingService.simulateAddSkill(userId, skillId, type, level, maxCircles));
    }

    @PostMapping("/{id}/endorse")
    @Operation(
        summary = "Recommander (endorser) une compétence mentor",
        description = "Ajoute un parrainage d'un pair sur une compétence OFFERED active. " +
                      "Auto-endorsement interdit (400) et un seul endorsement par pair (409). " +
                      "Met à jour dynamiquement le badge Mentor (NOUVEAU → CONFIRME → MENTOR_VERIFIE → TOP_MENTOR)."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Endorsement enregistré avec succès"),
        @ApiResponse(responseCode = "400", description = "Auto-endorsement interdit ou compétence non OFFERED/inactive"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide"),
        @ApiResponse(responseCode = "404", description = "Compétence membre introuvable"),
        @ApiResponse(responseCode = "409", description = "Déjà recommandé par cet utilisateur")
    })
    public ResponseEntity<EndorsementSummaryResponse> endorseUserSkill(
        @PathVariable Long id,
        @Valid @RequestBody(required = false) EndorsementRequest request,
        HttpServletRequest httpRequest
    ) {
        String endorserUserId = securityHelper.getUserId(httpRequest);
        EndorsementSummaryResponse summary = endorsementService.endorseUserSkill(id, endorserUserId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(summary);
    }

    @DeleteMapping("/{id}/endorse")
    @Operation(
        summary = "Retirer mon endorsement sur une compétence mentor",
        description = "Supprime la recommandation précédemment laissée par l'utilisateur connecté."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Endorsement retiré avec succès"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide"),
        @ApiResponse(responseCode = "404", description = "Aucun endorsement trouvé pour cet utilisateur")
    })
    public ResponseEntity<Void> removeEndorsement(@PathVariable Long id, HttpServletRequest httpRequest) {
        String endorserUserId = securityHelper.getUserId(httpRequest);
        endorsementService.removeEndorsement(id, endorserUserId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/endorsements")
    @Operation(
        summary = "Consulter les endorsements et le badge dynamique d'une compétence mentor",
        description = "Retourne le nombre de recommandations, le badge dynamique calculé et la liste des commentaires."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Synthèse des endorsements retournée"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide"),
        @ApiResponse(responseCode = "404", description = "Compétence membre introuvable")
    })
    public ResponseEntity<EndorsementSummaryResponse> getEndorsements(@PathVariable Long id,
                                                                      HttpServletRequest httpRequest) {
        String currentUserId = securityHelper.getUserId(httpRequest);
        return ResponseEntity.ok(endorsementService.getEndorsements(id, currentUserId));
    }

    @GetMapping("/top-mentors")
    @Operation(
        summary = "Classement des meilleurs mentors par fiabilité (endorsements & niveau)",
        description = "Retourne les mentors actifs classés par nombre d'endorsements puis par niveau d'expertise. " +
                      "Filtrable optionnellement par compétence (skillId)."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Classement des top mentors retourné"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide")
    })
    public ResponseEntity<List<TopMentorResponse>> getTopMentors(
        @Parameter(description = "Filtrer par identifiant de compétence (optionnel)")
        @RequestParam(required = false) Long skillId,

        @Parameter(description = "Nombre maximum de mentors à retourner (1 à 50)", example = "10")
        @RequestParam(defaultValue = "10") int limit,

        HttpServletRequest httpRequest
    ) {
        String currentUserId = securityHelper.getUserId(httpRequest);
        return ResponseEntity.ok(endorsementService.getTopMentors(skillId, limit, currentUserId));
    }

    @GetMapping("/me/stale")
    @Operation(
        summary = "Détecter mes offres inactives / à actualiser",
        description = "Analyse la fraîcheur des compétences OFFERED actives du membre connecté par rapport au seuil d'inactivité (en jours)."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Rapport de fraîcheur retourné"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide")
    })
    public ResponseEntity<StaleSkillsReportResponse> getMyStaleOffers(
        @Parameter(description = "Seuil d'inactivité en jours (0 à 365)", example = "90")
        @RequestParam(defaultValue = "90") int days,
        HttpServletRequest httpRequest
    ) {
        String userId = securityHelper.getUserId(httpRequest);
        return ResponseEntity.ok(staleSkillService.getMyStaleOffers(userId, days));
    }

    @PatchMapping("/{id}/refresh")
    @Operation(
        summary = "Confirmer la disponibilité d'une offre (actualiser sa date d'activité)",
        description = "Met à jour le timestamp d'activité d'une compétence OFFERED pour la marquer comme fraîche."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Offre confirmée et actualisée"),
        @ApiResponse(responseCode = "400", description = "Compétence inactive ou non OFFERED"),
        @ApiResponse(responseCode = "403", description = "Propriétaire ou ADMIN requis"),
        @ApiResponse(responseCode = "404", description = "Déclaration introuvable")
    })
    public ResponseEntity<UserSkillResponse> refreshUserSkill(@PathVariable Long id, HttpServletRequest httpRequest) {
        String currentUserId = securityHelper.getUserId(httpRequest);
        boolean admin = securityHelper.isAdmin(httpRequest);
        return ResponseEntity.ok(staleSkillService.refreshOffer(id, currentUserId, admin));
    }
}
