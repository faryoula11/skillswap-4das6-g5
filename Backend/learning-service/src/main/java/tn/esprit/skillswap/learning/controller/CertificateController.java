package tn.esprit.skillswap.learning.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tn.esprit.skillswap.learning.dto.CertificateRequest;
import tn.esprit.skillswap.learning.dto.CertificateResponse;
import tn.esprit.skillswap.learning.dto.CertificateVerification;
import tn.esprit.skillswap.learning.dto.RevokeRequest;
import tn.esprit.skillswap.learning.service.CertificateService;
import tn.esprit.skillswap.learning.util.Auth;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/certificates")
@Tag(name = "Certificat", description = "Certificats de competence : delivrance, verification publique, revocation")
public class CertificateController {

    private final CertificateService service;

    public CertificateController(CertificateService service) {
        this.service = service;
    }

    /**
     * 201, 400, 401, 403, 404, 409 - Demander un certificat a partir d'une tentative reussie.
     * Verifie l'echange (exchange-service), l'avis (review-service) et la competence (skill-service).
     */
    @PostMapping
    public ResponseEntity<CertificateResponse> issue(
            @RequestHeader(Auth.USER_ID) String userId,
            @Valid @RequestBody CertificateRequest request) {
        CertificateResponse created = service.issue(request.attemptId(), userId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    /** 200, 401, 403 - Tous les certificats, du plus recent au plus ancien (ADMIN). */
    @GetMapping
    public List<CertificateResponse> all(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles) {
        return service.all(Auth.isAdmin(roles));
    }

    /** 200, 401, 403, 404 - Un certificat par son id (proprietaire ou ADMIN). */
    @GetMapping("/{id}")
    public CertificateResponse get(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        return service.get(id, userId, Auth.isAdmin(roles));
    }

    /** 200, 401 - Mes certificats (valides et revoques). */
    @GetMapping("/me")
    public List<CertificateResponse> mine(@RequestHeader(Auth.USER_ID) String userId) {
        return service.mine(userId);
    }

    /** 200, 404 - Verification publique d'un certificat par son code (sans connexion). */
    @GetMapping("/verify/{code}")
    @SecurityRequirements
    public CertificateVerification verify(@PathVariable String code) {
        return service.verify(code);
    }

    /** 200, 400, 401, 403, 404, 409 - Revoquer un certificat (ADMIN). */
    @PatchMapping("/{id}/revoke")
    public CertificateResponse revoke(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id,
            @Valid @RequestBody RevokeRequest request) {
        return service.revoke(id, request.reason(), Auth.isAdmin(roles));
    }
}
