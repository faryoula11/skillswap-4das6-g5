package com.skillswap.forumservice.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import com.skillswap.forumservice.dto.*;
import com.skillswap.forumservice.entity.TopicStatus;
import com.skillswap.forumservice.security.CurrentUserProvider;
import com.skillswap.forumservice.service.ForumService;

import java.net.URI;

@RestController
@RequestMapping("/api/forum")
@Tag(name = "Sujets", description = "Questions posées par compétence et leurs réponses")
public class TopicController {

    private final ForumService forumService;
    private final CurrentUserProvider currentUser;

    public TopicController(ForumService forumService, CurrentUserProvider currentUser) {
        this.forumService = forumService;
        this.currentUser = currentUser;
    }

    @GetMapping("/topics")
    @Operation(summary = "Le fil des sujets (paginé)",
            description = "Filtres optionnels : skillId, status (OPEN, CLOSED), q (mot-clé), "
                    + "view (ALL, UNANSWERED, RESOLVED), author (ANYONE, ME, ANSWERED_BY_ME ; les deux derniers demandent un JWT), "
                    + "sort (RECENT, ANSWERS). Chaque sujet résolu contient l'aperçu de sa meilleure réponse.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page de sujets"),
            @ApiResponse(responseCode = "400", description = "Filtre invalide (ex. status inconnu)"),
            @ApiResponse(responseCode = "401", description = "author=ME ou ANSWERED_BY_ME sans jeton")
    })
    public PageResponse<TopicResponse> search(@RequestParam(required = false) Long skillId,
                                              @RequestParam(required = false) TopicStatus status,
                                              @RequestParam(required = false) String q,
                                              @RequestParam(defaultValue = "ALL") TopicView view,
                                              @RequestParam(defaultValue = "ANYONE") TopicAuthor author,
                                              @RequestParam(defaultValue = "RECENT") TopicSort sort,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "10") int size) {
        return forumService.searchTopics(skillId, status, q, view, author, sort,
                currentUser.optional().orElse(null), page, size);
    }

    @GetMapping("/rules")
    @Operation(summary = "Règles actuelles du forum (public)",
            description = "Valeurs lues dans le Config Server et rechargées par POST /actuator/refresh.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Règles actuelles du forum")
    })
    public ForumRulesResponse rules() {
        return forumService.rules();
    }

    @GetMapping("/stats")
    @Operation(summary = "Chiffres de la page Forum (public)",
            description = "Nombre de sujets, sans réponse et résolus ; 4 compétences les plus actives ; experts actifs.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Chiffres du forum")
    })
    public ForumStatsResponse stats() {
        return forumService.stats();
    }

    @GetMapping("/topics/{id}")
    @Operation(summary = "Consulter un sujet")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Le sujet"),
            @ApiResponse(responseCode = "404", description = "Sujet introuvable")
    })
    public TopicResponse get(@PathVariable Long id) {
        return forumService.getTopic(id);
    }

    @GetMapping("/me/topics")
    @Operation(summary = "Mes sujets")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Mes sujets"),
            @ApiResponse(responseCode = "401", description = "Jeton JWT absent ou invalide")
    })
    public PageResponse<TopicResponse> myTopics(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "10") int size) {
        return forumService.myTopics(currentUser.require(), page, size);
    }

    @PostMapping("/topics")
    @Operation(summary = "Créer un sujet", description = "Vérifie la compétence auprès de skill-service (OpenFeign) et publie forum.topic.created.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Sujet créé (en-tête Location)"),
            @ApiResponse(responseCode = "400", description = "Champs invalides (titre, contenu)"),
            @ApiResponse(responseCode = "401", description = "Jeton JWT absent ou invalide"),
            @ApiResponse(responseCode = "403", description = "Le membre ne participe pas à l'échange lié"),
            @ApiResponse(responseCode = "404", description = "Compétence ou échange introuvable"),
            @ApiResponse(responseCode = "409", description = "L'échange ne porte pas sur cette compétence"),
            @ApiResponse(responseCode = "503", description = "skill-service ou exchange-service indisponible")
    })
    public ResponseEntity<TopicResponse> create(@Valid @RequestBody TopicRequest request) {
        TopicResponse created = forumService.createTopic(request, currentUser.require());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/topics/{id}")
    @Operation(summary = "Modifier mon sujet")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Sujet modifié"),
            @ApiResponse(responseCode = "400", description = "Champs invalides"),
            @ApiResponse(responseCode = "401", description = "Jeton JWT absent ou invalide"),
            @ApiResponse(responseCode = "403", description = "Seul l'auteur peut modifier"),
            @ApiResponse(responseCode = "404", description = "Sujet introuvable"),
            @ApiResponse(responseCode = "409", description = "Sujet fermé")
    })
    public TopicResponse update(@PathVariable Long id, @Valid @RequestBody TopicUpdateRequest request) {
        return forumService.updateTopic(id, request, currentUser.require());
    }

    @DeleteMapping("/topics/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un sujet (auteur ou ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Sujet supprimé"),
            @ApiResponse(responseCode = "401", description = "Jeton JWT absent ou invalide"),
            @ApiResponse(responseCode = "403", description = "Ni auteur ni ADMIN"),
            @ApiResponse(responseCode = "404", description = "Sujet introuvable")
    })
    public void delete(@PathVariable Long id) {
        forumService.deleteTopic(id, currentUser.require());
    }

    @PatchMapping("/topics/{id}/close")
    @Operation(summary = "Fermer un sujet (auteur ou ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Sujet fermé"),
            @ApiResponse(responseCode = "401", description = "Jeton JWT absent ou invalide"),
            @ApiResponse(responseCode = "403", description = "Ni auteur ni ADMIN"),
            @ApiResponse(responseCode = "404", description = "Sujet introuvable"),
            @ApiResponse(responseCode = "409", description = "Sujet déjà fermé")
    })
    public TopicResponse close(@PathVariable Long id) {
        return forumService.closeTopic(id, currentUser.require());
    }

    @GetMapping("/topics/{id}/answers")
    @Operation(summary = "Réponses d'un sujet (meilleure réponse d'abord, puis par score)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page de réponses"),
            @ApiResponse(responseCode = "404", description = "Sujet introuvable")
    })
    public PageResponse<AnswerResponse> answers(@PathVariable Long id,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return forumService.listAnswers(id, page, size);
    }

    @PostMapping("/topics/{id}/answers")
    @Operation(summary = "Répondre à un sujet", description = "Publie forum.answer.created.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Réponse publiée (en-tête Location)"),
            @ApiResponse(responseCode = "400", description = "Réponse vide ou trop courte (règle du Config Server)"),
            @ApiResponse(responseCode = "401", description = "Jeton JWT absent ou invalide"),
            @ApiResponse(responseCode = "404", description = "Sujet introuvable"),
            @ApiResponse(responseCode = "409", description = "Sujet fermé")
    })
    public ResponseEntity<AnswerResponse> answer(@PathVariable Long id, @Valid @RequestBody AnswerRequest request) {
        AnswerResponse created = forumService.addAnswer(id, request, currentUser.require());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/forum/answers/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }
}
