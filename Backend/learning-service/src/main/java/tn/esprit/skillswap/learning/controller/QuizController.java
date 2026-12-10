package tn.esprit.skillswap.learning.controller;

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

    /** 201, 400 - Creer un quiz (statut DRAFT). */
    @PostMapping
    public ResponseEntity<QuizResponse> create(
            @RequestHeader(Auth.USER_ID) String userId,
            @Valid @RequestBody QuizRequest request) {
        QuizResponse created = service.create(request, userId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    /** 200, 400 - Rechercher des quiz (pagine), filtres facultatifs skillId et status. */
    @GetMapping
    public PageResponse<QuizSummary> search(
            @RequestParam(required = false) Long skillId,
            @RequestParam(required = false) QuizStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return service.search(skillId, status, page, size);
    }

    /** 200, 401, 403, 404 - Vue complete avec les bonnes reponses (createur ou ADMIN). */
    @GetMapping("/{id}")
    public QuizResponse get(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        return service.get(id, userId, Auth.isAdmin(roles));
    }

    /** 200, 404, 409 - Vue apprenant sans les bonnes reponses (quiz publie). */
    @GetMapping("/{id}/take")
    public QuizTakeResponse take(@PathVariable Long id) {
        return service.getForTake(id);
    }

    /** 200, 400, 401, 403, 404, 409 - Modifier un quiz en brouillon. */
    @PutMapping("/{id}")
    public QuizResponse update(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id,
            @Valid @RequestBody QuizRequest request) {
        return service.update(id, request, userId, Auth.isAdmin(roles));
    }

    /** 204, 401, 403, 404, 409 - Supprimer un quiz sans tentative. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        service.delete(id, userId, Auth.isAdmin(roles));
        return ResponseEntity.noContent().build();
    }

    /** 200, 401, 403, 404, 409 - Publier : le quiz devient passable. */
    @PatchMapping("/{id}/publish")
    public QuizResponse publish(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        return service.publish(id, userId, Auth.isAdmin(roles));
    }

    /** 200, 401, 403, 404, 409 - Archiver un quiz publie. */
    @PatchMapping("/{id}/archive")
    public QuizResponse archive(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        return service.archive(id, userId, Auth.isAdmin(roles));
    }

    /** 201, 400, 401, 403, 404, 409 - Ajouter une question a un quiz en brouillon. */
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
