package com.skillswap.skillservice.controller;

import com.skillswap.skillservice.dto.MarketRadarResponse;
import com.skillswap.skillservice.dto.PageResponse;
import com.skillswap.skillservice.dto.SkillDuplicateCandidateResponse;
import com.skillswap.skillservice.dto.SkillMergeRequest;
import com.skillswap.skillservice.dto.SkillMergeResponse;
import com.skillswap.skillservice.dto.SkillPathResponse;
import com.skillswap.skillservice.dto.SkillPrerequisiteRequest;
import com.skillswap.skillservice.dto.SkillRequest;
import com.skillswap.skillservice.dto.SkillResponse;
import com.skillswap.skillservice.dto.SkillsStatsResponse;
import com.skillswap.skillservice.dto.StaleSkillsReportResponse;
import com.skillswap.skillservice.model.MarketStatus;
import com.skillswap.skillservice.security.SecurityContextHelper;
import com.skillswap.skillservice.service.MarketRadarService;
import com.skillswap.skillservice.service.SkillCatalogMaintenanceService;
import com.skillswap.skillservice.service.SkillPathService;
import com.skillswap.skillservice.service.SkillService;
import com.skillswap.skillservice.service.StaleSkillService;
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
@RequestMapping("/api/skills")
@Tag(name = "Catalogue", description = "Consultation publique et administration du catalogue des compétences")
public class SkillController {

    private final SkillService skillService;
    private final MarketRadarService marketRadarService;
    private final SkillCatalogMaintenanceService maintenanceService;
    private final SkillPathService skillPathService;
    private final StaleSkillService staleSkillService;
    private final SecurityContextHelper securityHelper;

    public SkillController(SkillService skillService,
                           MarketRadarService marketRadarService,
                           SkillCatalogMaintenanceService maintenanceService,
                           SkillPathService skillPathService,
                           StaleSkillService staleSkillService,
                           SecurityContextHelper securityHelper) {
        this.skillService = skillService;
        this.marketRadarService = marketRadarService;
        this.maintenanceService = maintenanceService;
        this.skillPathService = skillPathService;
        this.staleSkillService = staleSkillService;
        this.securityHelper = securityHelper;
    }

    @GetMapping
    @Operation(
        summary = "Consulter et rechercher dans le catalogue de compétences",
        description = "Accès public. Recherche paginée par mot-clé (q) et filtrage par catégorie (categoryId)."
    )
    @ApiResponse(responseCode = "200", description = "Page de compétences retournée avec succès")
    public ResponseEntity<PageResponse<SkillResponse>> searchSkills(
        @Parameter(description = "Filtrer par catégorie (optionnel)")
        @RequestParam(required = false) Long categoryId,

        @Parameter(description = "Recherche textuelle sur le nom ou la description (optionnel)")
        @RequestParam(required = false) String q,

        @PageableDefault(size = 10, sort = "name", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        return ResponseEntity.ok(skillService.searchCatalog(categoryId, q, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une compétence par son identifiant", description = "Accès public.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Compétence trouvée"),
        @ApiResponse(responseCode = "404", description = "Compétence introuvable")
    })
    public ResponseEntity<SkillResponse> getSkillById(@PathVariable Long id) {
        return ResponseEntity.ok(skillService.getSkillById(id));
    }

    @PostMapping
    @Operation(summary = "Ajouter une compétence au catalogue", description = "Réservé à l'ADMIN (JWT Keycloak avec rôle ADMIN).")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Compétence créée avec succès"),
        @ApiResponse(responseCode = "400", description = "Données invalides"),
        @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis"),
        @ApiResponse(responseCode = "404", description = "Catégorie parente introuvable"),
        @ApiResponse(responseCode = "409", description = "Nom de compétence déjà utilisé")
    })
    public ResponseEntity<SkillResponse> createSkill(@Valid @RequestBody SkillRequest request,
                                                     HttpServletRequest httpRequest) {
        securityHelper.requireAdmin(httpRequest);
        SkillResponse response = skillService.createSkill(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une compétence du catalogue", description = "Réservé à l'ADMIN.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Compétence mise à jour"),
        @ApiResponse(responseCode = "400", description = "Données invalides"),
        @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis"),
        @ApiResponse(responseCode = "404", description = "Compétence ou catégorie introuvable"),
        @ApiResponse(responseCode = "409", description = "Nom déjà utilisé")
    })
    public ResponseEntity<SkillResponse> updateSkill(@PathVariable Long id,
                                                     @Valid @RequestBody SkillRequest request,
                                                     HttpServletRequest httpRequest) {
        securityHelper.requireAdmin(httpRequest);
        return ResponseEntity.ok(skillService.updateSkill(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une compétence du catalogue", description = "Réservé à l'ADMIN.")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Compétence supprimée"),
        @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis"),
        @ApiResponse(responseCode = "404", description = "Compétence introuvable")
    })
    public ResponseEntity<Void> deleteSkill(@PathVariable Long id, HttpServletRequest httpRequest) {
        securityHelper.requireAdmin(httpRequest);
        skillService.deleteSkill(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/stats")
    @Operation(
        summary = "Statistiques globales du catalogue et des compétences",
        description = "Réservé à l'ADMIN : nombre total de catégories, compétences, compétences offertes vs recherchées."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Statistiques calculées"),
        @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    })
    public ResponseEntity<SkillsStatsResponse> getStats(HttpServletRequest httpRequest) {
        securityHelper.requireAdmin(httpRequest);
        return ResponseEntity.ok(skillService.getStats());
    }

    @GetMapping("/market-radar")
    @Operation(
        summary = "Radar économique Offre / Demande des compétences",
        description = "Analyse le ratio Demande (WANTED) / Offre (OFFERED) de chaque compétence, détecte les pénuries critiques de mentors et suggère un multiplicateur de crédit-temps."
    )
    @ApiResponse(responseCode = "200", description = "Radar économique calculé avec succès")
    public ResponseEntity<MarketRadarResponse> getMarketRadar(
        @Parameter(description = "Filtrer par catégorie (optionnel)")
        @RequestParam(required = false) Long categoryId,

        @Parameter(description = "Filtrer par statut de marché : PENURIE_CRITIQUE, HAUTE_DEMANDE, EQUILIBRE, SATURE, INACTIF (optionnel)")
        @RequestParam(required = false) MarketStatus status
    ) {
        return ResponseEntity.ok(marketRadarService.analyzeMarket(categoryId, status));
    }

    @GetMapping("/duplicates")
    @Operation(
        summary = "Détecter les doublons potentiels dans le catalogue (ADMIN)",
        description = "Analyse lexicale (normalisation + distance de Levenshtein) pour repérer les compétences proches ou en double (ex: SpringBoot vs Spring Boot)."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Liste des doublons potentiels retournée"),
        @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    })
    public ResponseEntity<List<SkillDuplicateCandidateResponse>> detectDuplicates(HttpServletRequest httpRequest) {
        securityHelper.requireAdmin(httpRequest);
        return ResponseEntity.ok(maintenanceService.detectPotentialDuplicates());
    }

    @PostMapping("/merge")
    @Operation(
        summary = "Fusionner une compétence doublon vers une compétence officielle (ADMIN)",
        description = "Réaffecte transactionnellement tous les UserSkill, migre les endorsements sans doublon, fusionne les notes moyennes puis supprime la compétence source."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Fusion réalisée avec succès"),
        @ApiResponse(responseCode = "400", description = "Requête invalide (source == cible)"),
        @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis"),
        @ApiResponse(responseCode = "404", description = "Compétence source ou cible introuvable")
    })
    public ResponseEntity<SkillMergeResponse> mergeSkills(@Valid @RequestBody SkillMergeRequest request,
                                                          HttpServletRequest httpRequest) {
        securityHelper.requireAdmin(httpRequest);
        return ResponseEntity.ok(maintenanceService.mergeSkills(request.getSourceSkillId(), request.getTargetSkillId()));
    }

    @GetMapping("/{id}/path")
    @Operation(
        summary = "Consulter le parcours de prérequis (SkillPath) d'une compétence",
        description = "Accès public. Retourne les prérequis ordonnés dans le catalogue et les compétences débloquées ensuite. " +
                      "Si connecté, indique les prérequis déjà maîtrisés et le taux de préparation."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Parcours calculé avec succès"),
        @ApiResponse(responseCode = "404", description = "Compétence introuvable")
    })
    public ResponseEntity<SkillPathResponse> getSkillPath(@PathVariable Long id, HttpServletRequest httpRequest) {
        String optionalUserId = securityHelper.getOptionalUserId(httpRequest);
        return ResponseEntity.ok(skillPathService.getSkillPath(id, optionalUserId));
    }

    @PostMapping("/{id}/prerequisites")
    @Operation(
        summary = "Ajouter un prérequis pédagogique à une compétence (ADMIN)",
        description = "Crée un lien dans le graphe SkillPath avec détection anti-cycle."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Prérequis ajouté"),
        @ApiResponse(responseCode = "400", description = "Cycle détecté ou auto-prérequis interdit"),
        @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis"),
        @ApiResponse(responseCode = "404", description = "Compétence introuvable"),
        @ApiResponse(responseCode = "409", description = "Lien déjà existant")
    })
    public ResponseEntity<SkillPathResponse> addPrerequisite(@PathVariable Long id,
                                                             @Valid @RequestBody SkillPrerequisiteRequest request,
                                                             HttpServletRequest httpRequest) {
        securityHelper.requireAdmin(httpRequest);
        String optionalUserId = securityHelper.getOptionalUserId(httpRequest);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(skillPathService.addPrerequisite(id, request, optionalUserId));
    }

    @DeleteMapping("/{id}/prerequisites/{prerequisiteSkillId}")
    @Operation(summary = "Retirer un prérequis pédagogique (ADMIN)")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Prérequis supprimé"),
        @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis"),
        @ApiResponse(responseCode = "404", description = "Lien introuvable")
    })
    public ResponseEntity<Void> removePrerequisite(@PathVariable Long id,
                                                   @PathVariable Long prerequisiteSkillId,
                                                   HttpServletRequest httpRequest) {
        securityHelper.requireAdmin(httpRequest);
        skillPathService.removePrerequisite(id, prerequisiteSkillId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/stale-offers")
    @Operation(
        summary = "Rapport global des offres inactives / fantômes (ADMIN)",
        description = "Détecte les offres OFFERED actives non actualisées depuis le seuil indiqué (en jours)."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Rapport généré"),
        @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    })
    public ResponseEntity<StaleSkillsReportResponse> getGlobalStaleOffers(
        @Parameter(description = "Seuil d'inactivité en jours (0 à 365)", example = "90")
        @RequestParam(defaultValue = "90") int days,
        HttpServletRequest httpRequest
    ) {
        securityHelper.requireAdmin(httpRequest);
        return ResponseEntity.ok(staleSkillService.getGlobalStaleOffers(days));
    }
}
