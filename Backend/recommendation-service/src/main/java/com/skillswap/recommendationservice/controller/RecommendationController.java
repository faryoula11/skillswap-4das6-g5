package com.skillswap.recommendationservice.controller;

import com.skillswap.recommendationservice.dto.GraphStatsResponse;
import com.skillswap.recommendationservice.dto.RecommendedSkillResponse;
import com.skillswap.recommendationservice.dto.RecommendedTeacherResponse;
import com.skillswap.recommendationservice.service.RecommendationGraphService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/recommendations")
@Tag(name = "Recommandations (Graphe Neo4j)", description = "Recommandations de compétences, meilleurs enseignants et statistiques du graphe")
public class RecommendationController {

    private final RecommendationGraphService graphService;

    public RecommendationController(RecommendationGraphService graphService) {
        this.graphService = graphService;
    }

    @GetMapping("/skills")
    @Operation(
        summary = "Recommander des compétences à apprendre",
        description = "Requête Cypher de filtrage collaboratif : propose les compétences apprises ou maîtrisées " +
                      "par les membres ayant un profil proche de userId (par défaut : l'utilisateur connecté via JWT)."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Liste de compétences recommandées"),
        @ApiResponse(responseCode = "400", description = "Paramètre invalide"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide"),
        @ApiResponse(responseCode = "503", description = "Base Neo4j indisponible")
    })
    public ResponseEntity<List<RecommendedSkillResponse>> recommendSkills(
        @Parameter(description = "Identifiant Keycloak du membre (optionnel : utilise le sub du JWT si omis)")
        @RequestParam(required = false) String userId,

        @Parameter(description = "Nombre maximum de recommandations (1 à 50)", example = "5")
        @RequestParam(defaultValue = "5") int limit,

        @AuthenticationPrincipal Jwt jwt
    ) {
        if (limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Le paramètre 'limit' doit être compris entre 1 et 50.");
        }
        String targetUserId = (userId != null && !userId.isBlank())
            ? userId.trim()
            : (jwt != null ? jwt.getSubject() : null);

        if (targetUserId == null || targetUserId.isBlank()) {
            throw new IllegalArgumentException("L'identifiant utilisateur (userId ou claim sub du JWT) est requis.");
        }
        return ResponseEntity.ok(graphService.recommendSkillsForUser(targetUserId, limit));
    }

    @GetMapping("/teachers")
    @Operation(
        summary = "Recommander les meilleurs enseignants d'une compétence",
        description = "Classe les membres qui offrent la compétence demandée (relation OFFERS) par note moyenne (RATED), " +
                      "puis nombre d'échanges complétés (TAUGHT), puis niveau d'expertise."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Liste des meilleurs enseignants"),
        @ApiResponse(responseCode = "400", description = "Paramètre skillId manquant ou limit invalide"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide"),
        @ApiResponse(responseCode = "503", description = "Base Neo4j indisponible")
    })
    public ResponseEntity<List<RecommendedTeacherResponse>> recommendTeachers(
        @Parameter(description = "Identifiant de la compétence recherchée", required = true, example = "1")
        @RequestParam Long skillId,

        @Parameter(description = "Nombre maximum d'enseignants à retourner (1 à 50)", example = "5")
        @RequestParam(defaultValue = "5") int limit
    ) {
        if (limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Le paramètre 'limit' doit être compris entre 1 et 50.");
        }
        return ResponseEntity.ok(graphService.recommendTeachersForSkill(skillId, limit));
    }

    @GetMapping("/stats")
    @Operation(
        summary = "Statistiques globales du graphe Neo4j",
        description = "Réservé au rôle ADMIN : nombre total de nœuds Member, Skill et de relations OFFERS, WANTS, LEARNED, RATED."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Statistiques du graphe retournées"),
        @ApiResponse(responseCode = "401", description = "Jeton JWT Keycloak manquant ou invalide"),
        @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis"),
        @ApiResponse(responseCode = "503", description = "Base Neo4j indisponible")
    })
    public ResponseEntity<GraphStatsResponse> getStats() {
        return ResponseEntity.ok(graphService.getGraphStats());
    }
}
