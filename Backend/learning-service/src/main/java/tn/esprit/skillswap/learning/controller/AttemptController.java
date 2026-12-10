package tn.esprit.skillswap.learning.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tn.esprit.skillswap.learning.dto.AttemptRequest;
import tn.esprit.skillswap.learning.dto.AttemptResponse;
import tn.esprit.skillswap.learning.dto.AttemptSummary;
import tn.esprit.skillswap.learning.dto.PageResponse;
import tn.esprit.skillswap.learning.service.AttemptService;
import tn.esprit.skillswap.learning.util.Auth;

import java.net.URI;

@RestController
@Tag(name = "Tentative", description = "Passer un quiz et consulter ses resultats")
public class AttemptController {

    private final AttemptService service;

    public AttemptController(AttemptService service) {
        this.service = service;
    }

    /** 201, 400, 401, 404, 409 - Passer un quiz : correction, score, validation, badge. */
    @PostMapping("/api/quizzes/{quizId}/attempts")
    public ResponseEntity<AttemptResponse> submit(
            @RequestHeader(Auth.USER_ID) String userId,
            @PathVariable Long quizId,
            @Valid @RequestBody AttemptRequest request) {
        AttemptResponse result = service.submit(quizId, request, userId);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/attempts/{id}").buildAndExpand(result.attemptId()).toUri();
        return ResponseEntity.created(location).body(result);
    }

    /** 200, 400, 401 - Mes tentatives (pagine, la plus recente d'abord). */
    @GetMapping("/api/attempts/me")
    public PageResponse<AttemptSummary> mine(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return service.myAttempts(userId, page, size);
    }

    /** 200, 401, 403, 404 - Consulter une tentative (proprietaire ou ADMIN). */
    @GetMapping("/api/attempts/{id}")
    public AttemptSummary get(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        return service.getAttempt(id, userId, Auth.isAdmin(roles));
    }
}
