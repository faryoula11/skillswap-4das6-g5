package tn.esprit.skillswap.learning.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tn.esprit.skillswap.learning.dto.PageResponse;
import tn.esprit.skillswap.learning.dto.QuestionRequest;
import tn.esprit.skillswap.learning.dto.QuizRequest;
import tn.esprit.skillswap.learning.dto.QuizResponse;
import tn.esprit.skillswap.learning.dto.QuizSummary;
import tn.esprit.skillswap.learning.dto.QuizTakeResponse;
import tn.esprit.skillswap.learning.model.QuizStatus;
import tn.esprit.skillswap.learning.service.QuizService;
import tn.esprit.skillswap.learning.util.Auth;

import java.net.URI;

@RestController
@RequestMapping("/api/quizzes")
@Tag(name = "Quiz", description = "Questionnaires d'evaluation lies aux competences")
public class QuizController {

    private final QuizService service;

    public QuizController(QuizService service) {
        this.service = service;
    }

    @Operation(summary = "Creer un quiz",
            description = "Le quiz est cree en brouillon (DRAFT). L'appelant en devient le createur.")
    @ApiResponse(responseCode = "201", description = "Quiz cree")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @PostMapping
    public ResponseEntity<QuizResponse> create(
            @RequestHeader(Auth.USER_ID) String userId,
            @Valid @RequestBody QuizRequest request) {
        QuizResponse created = service.create(request, userId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Rechercher des quiz",
            description = "Liste paginee. Filtres facultatifs : skillId et status.")
    @ApiResponse(responseCode = "200", description = "Page de quiz")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @GetMapping
    public PageResponse<QuizSummary> search(
            @RequestParam(required = false) Long skillId,
            @RequestParam(required = false) QuizStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return service.search(skillId, status, page, size);
    }

    @Operation(summary = "Consulter un quiz complet",
            description = "Avec les bonnes reponses : reserve au createur ou a un ADMIN.")
    @ApiResponse(responseCode = "200", description = "Quiz trouve")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @GetMapping("/{id}")
    public QuizResponse get(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        return service.get(id, userId, Auth.isAdmin(roles));
    }

    @Operation(summary = "Afficher un quiz a passer",
            description = "Vue apprenant, sans les bonnes reponses. Le quiz doit etre publie.")
    @ApiResponse(responseCode = "200", description = "Quiz a passer")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @ApiResponse(responseCode = "409", ref = "Conflict")
    @GetMapping("/{id}/take")
    public QuizTakeResponse take(@PathVariable Long id) {
        return service.getForTake(id);
    }

    @Operation(summary = "Modifier un quiz",
            description = "Quiz en brouillon seulement, par son createur ou un ADMIN.")
    @ApiResponse(responseCode = "200", description = "Quiz modifie")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @ApiResponse(responseCode = "409", ref = "Conflict")
    @PutMapping("/{id}")
    public QuizResponse update(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id,
            @Valid @RequestBody QuizRequest request) {
        return service.update(id, request, userId, Auth.isAdmin(roles));
    }

    @Operation(summary = "Supprimer un quiz",
            description = "Impossible si le quiz a deja des tentatives.")
    @ApiResponse(responseCode = "204", description = "Quiz supprime")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @ApiResponse(responseCode = "409", ref = "Conflict")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        service.delete(id, userId, Auth.isAdmin(roles));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Publier un quiz",
            description = "DRAFT devient PUBLISHED. Il faut au moins une question.")
    @ApiResponse(responseCode = "200", description = "Quiz publie")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @ApiResponse(responseCode = "409", ref = "Conflict")
    @PatchMapping("/{id}/publish")
    public QuizResponse publish(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        return service.publish(id, userId, Auth.isAdmin(roles));
    }

    @Operation(summary = "Archiver un quiz",
            description = "PUBLISHED devient ARCHIVED.")
    @ApiResponse(responseCode = "200", description = "Quiz archive")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @ApiResponse(responseCode = "409", ref = "Conflict")
    @PatchMapping("/{id}/archive")
    public QuizResponse archive(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        return service.archive(id, userId, Auth.isAdmin(roles));
    }

    @Operation(summary = "Ajouter une question",
            description = "Quiz en brouillon seulement. 2 a 6 options, au moins une bonne et une mauvaise.")
    @ApiResponse(responseCode = "201", description = "Question ajoutee")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @ApiResponse(responseCode = "409", ref = "Conflict")
    @PostMapping("/{id}/questions")
    public ResponseEntity<QuizResponse.QuestionResponse> addQuestion(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id,
            @Valid @RequestBody QuestionRequest request) {
        QuizResponse.QuestionResponse created = service.addQuestion(id, request, userId, Auth.isAdmin(roles));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/questions/{questionId}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }
}
