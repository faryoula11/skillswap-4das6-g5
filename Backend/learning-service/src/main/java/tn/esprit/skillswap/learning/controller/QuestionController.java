package tn.esprit.skillswap.learning.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.skillswap.learning.dto.QuestionRequest;
import tn.esprit.skillswap.learning.dto.QuizResponse;
import tn.esprit.skillswap.learning.service.QuizService;
import tn.esprit.skillswap.learning.util.Auth;

@RestController
@RequestMapping("/api/questions")
@Tag(name = "Question", description = "Questions a choix multiples d'un quiz en brouillon")
public class QuestionController {

    private final QuizService service;

    public QuestionController(QuizService service) {
        this.service = service;
    }

    @Operation(summary = "Modifier une question",
            description = "Les options sont remplacees. Quiz en brouillon seulement, par son createur ou un ADMIN.")
    @ApiResponse(responseCode = "200", description = "Question modifiee")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @ApiResponse(responseCode = "409", ref = "Conflict")
    @PutMapping("/{id}")
    public QuizResponse.QuestionResponse update(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id,
            @Valid @RequestBody QuestionRequest request) {
        return service.updateQuestion(id, request, userId, Auth.isAdmin(roles));
    }

    @Operation(summary = "Supprimer une question",
            description = "Quiz en brouillon seulement, par son createur ou un ADMIN.")
    @ApiResponse(responseCode = "204", description = "Question supprimee")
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
        service.deleteQuestion(id, userId, Auth.isAdmin(roles));
        return ResponseEntity.noContent().build();
    }
}
