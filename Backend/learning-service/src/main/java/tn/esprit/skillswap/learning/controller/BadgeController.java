package tn.esprit.skillswap.learning.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tn.esprit.skillswap.learning.dto.BadgeRequest;
import tn.esprit.skillswap.learning.dto.BadgeResponse;
import tn.esprit.skillswap.learning.dto.UserBadgeResponse;
import tn.esprit.skillswap.learning.service.BadgeService;
import tn.esprit.skillswap.learning.util.Auth;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/badges")
@Tag(name = "Badge", description = "Catalogue des badges (ADMIN) et badges obtenus")
public class BadgeController {

    private final BadgeService service;

    public BadgeController(BadgeService service) {
        this.service = service;
    }

    @Operation(summary = "Catalogue des badges",
            description = "Du plus facile au plus difficile a obtenir.")
    @ApiResponse(responseCode = "200", description = "Liste des badges")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @GetMapping
    public List<BadgeResponse> list() {
        return service.list();
    }

    @Operation(summary = "Mes badges obtenus",
            description = "Badges de l'utilisateur connecte.")
    @ApiResponse(responseCode = "200", description = "Liste des badges obtenus")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @GetMapping("/me")
    public List<UserBadgeResponse> mine(@RequestHeader(Auth.USER_ID) String userId) {
        return service.myBadges(userId);
    }

    @Operation(summary = "Consulter un badge du catalogue")
    @ApiResponse(responseCode = "200", description = "Badge trouve")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @GetMapping("/{id}")
    public BadgeResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @Operation(summary = "Creer un badge (ADMIN)",
            description = "Le code du badge doit etre unique.")
    @ApiResponse(responseCode = "201", description = "Badge cree")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "409", ref = "Conflict")
    @PostMapping
    public ResponseEntity<BadgeResponse> create(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @Valid @RequestBody BadgeRequest request) {
        BadgeResponse created = service.create(request, Auth.isAdmin(roles));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Modifier un badge (ADMIN)",
            description = "Le code du badge doit rester unique.")
    @ApiResponse(responseCode = "200", description = "Badge modifie")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @ApiResponse(responseCode = "409", ref = "Conflict")
    @PutMapping("/{id}")
    public BadgeResponse update(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id,
            @Valid @RequestBody BadgeRequest request) {
        return service.update(id, request, Auth.isAdmin(roles));
    }

    @Operation(summary = "Supprimer un badge (ADMIN)",
            description = "Impossible si le badge a deja ete attribue.")
    @ApiResponse(responseCode = "204", description = "Badge supprime")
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
        service.delete(id, Auth.isAdmin(roles));
        return ResponseEntity.noContent().build();
    }
}
