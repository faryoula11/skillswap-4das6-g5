package tn.esprit.skillswap.learning.controller;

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

    /** 200 - Catalogue des badges, du plus facile au plus difficile. */
    @GetMapping
    public List<BadgeResponse> list() {
        return service.list();
    }

    /** 200, 401 - Mes badges obtenus. */
    @GetMapping("/me")
    public List<UserBadgeResponse> mine(@RequestHeader(Auth.USER_ID) String userId) {
        return service.myBadges(userId);
    }

    /** 200, 404 - Un badge du catalogue par son id. */
    @GetMapping("/{id}")
    public BadgeResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    /** 201, 400, 401, 403, 409 - Creer un badge (ADMIN). */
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

    /** 200, 400, 401, 403, 404, 409 - Modifier un badge (ADMIN). */
    @PutMapping("/{id}")
    public BadgeResponse update(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id,
            @Valid @RequestBody BadgeRequest request) {
        return service.update(id, request, Auth.isAdmin(roles));
    }

    /** 204, 401, 403, 404, 409 - Supprimer un badge (ADMIN). */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        service.delete(id, Auth.isAdmin(roles));
        return ResponseEntity.noContent().build();
    }
}
