package tn.esprit.skillswap.learning.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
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

    @Operation(summary = "Demander un certificat",
            description = "A partir d'une tentative reussie, liee a un echange termine dont l'appelant est l'apprenant. Un seul certificat valide par competence.")
    @ApiResponse(responseCode = "201", description = "Certificat delivre")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @ApiResponse(responseCode = "409", ref = "Conflict")
    @PostMapping
    public ResponseEntity<CertificateResponse> issue(
            @RequestHeader(Auth.USER_ID) String userId,
            @Valid @RequestBody CertificateRequest request) {
        CertificateResponse created = service.issue(request.attemptId(), userId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Tous les certificats (ADMIN)",
            description = "Du plus recent au plus ancien.")
    @ApiResponse(responseCode = "200", description = "Liste des certificats")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @GetMapping
    public List<CertificateResponse> all(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles) {
        return service.all(Auth.isAdmin(roles));
    }

    @Operation(summary = "Consulter un certificat",
            description = "Reserve au proprietaire du certificat ou a un ADMIN.")
    @ApiResponse(responseCode = "200", description = "Certificat trouve")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @GetMapping("/{id}")
    public CertificateResponse get(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id) {
        return service.get(id, userId, Auth.isAdmin(roles));
    }

    @Operation(summary = "Mes certificats",
            description = "Certificats valides et revoques de l'utilisateur connecte.")
    @ApiResponse(responseCode = "200", description = "Liste des certificats")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @GetMapping("/me")
    public List<CertificateResponse> mine(@RequestHeader(Auth.USER_ID) String userId) {
        return service.mine(userId);
    }

    @Operation(summary = "Verifier un certificat par son code",
            description = "Verification publique, sans connexion. L'identite de l'apprenant n'est pas renvoyee.")
    @ApiResponse(responseCode = "200", description = "Certificat trouve : le champ valid indique s'il est encore valide")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @GetMapping("/verify/{code}")
    @SecurityRequirements
    public CertificateVerification verify(@PathVariable String code) {
        return service.verify(code);
    }

    @Operation(summary = "Revoquer un certificat (ADMIN)",
            description = "Le motif est obligatoire. Un certificat deja revoque renvoie 409.")
    @ApiResponse(responseCode = "200", description = "Certificat revoque")
    @ApiResponse(responseCode = "400", ref = "BadRequest")
    @ApiResponse(responseCode = "401", ref = "Unauthorized")
    @ApiResponse(responseCode = "403", ref = "Forbidden")
    @ApiResponse(responseCode = "404", ref = "NotFound")
    @ApiResponse(responseCode = "409", ref = "Conflict")
    @PatchMapping("/{id}/revoke")
    public CertificateResponse revoke(
            @RequestHeader(Auth.USER_ID) String userId,
            @RequestHeader(value = Auth.USER_ROLES, required = false) String roles,
            @PathVariable Long id,
            @Valid @RequestBody RevokeRequest request) {
        return service.revoke(id, request.reason(), Auth.isAdmin(roles));
    }
}
