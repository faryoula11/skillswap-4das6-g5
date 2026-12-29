package com.skillswap.credit.controller;

import com.skillswap.credit.dto.*;
import com.skillswap.credit.enums.HoldStatus;
import com.skillswap.credit.enums.TransactionType;
import com.skillswap.credit.enums.WalletStatus;
import com.skillswap.credit.service.CreditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/credits")
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Jeton JWT absent, expiré ou invalide",
                content = @Content(schema = @Schema(hidden = true)))
})
@Tag(name = "Crédits & Portefeuille", description = "Gestion des portefeuilles de crédits-temps, réservations (escrow) et transactions")
public class CreditController {

    private final CreditService service;

    public CreditController(CreditService service) {
        this.service = service;
    }

    // ---- Endpoints Membre connecté ----

    @Operation(summary = "Consulter ou initialiser mon portefeuille", description = "Retourne le portefeuille de l'utilisateur connecté (ou le crée avec le bonus de bienvenue)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Portefeuille retourné (créé avec le bonus de bienvenue s'il n'existait pas)")
    })
    @GetMapping("/me")
    public WalletResponse getMyWallet(@AuthenticationPrincipal Jwt jwt) {
        return service.myWallet(jwt.getSubject());
    }

    @Operation(summary = "Résumé complet de mon portefeuille", description = "Inclut solde disponible, crédits bloqués en escrow, seuil de solde faible et statistiques")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Résumé retourné")
    })
    @GetMapping("/me/summary")
    public WalletSummaryResponse getMyWalletSummary(@AuthenticationPrincipal Jwt jwt) {
        return service.myWalletSummary(jwt.getSubject());
    }

    @Operation(summary = "Vérifier si mon solde couvre un montant donné")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Résultat de la vérification"),
            @ApiResponse(responseCode = "400", description = "Montant absent ou invalide", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/me/check")
    public BalanceCheckResponse checkMyBalance(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam java.math.BigDecimal amount
    ) {
        return service.checkMyBalance(jwt.getSubject(), amount);
    }

    @Operation(summary = "Historique paginé de mes transactions")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page de transactions"),
            @ApiResponse(responseCode = "400", description = "Filtres ou pagination invalides", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/me/transactions")
    public Page<TransactionResponse> myTransactions(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) Long exchangeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return service.myTransactions(jwt.getSubject(), type, exchangeId, startDate, endDate, page, size);
    }

    @Operation(summary = "Mes réservations (escrow)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste des réservations")
    })
    @GetMapping("/me/holds")
    public List<HoldResponse> myHolds(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) HoldStatus status
    ) {
        return service.myHolds(jwt.getSubject(), status);
    }

    @Operation(summary = "Consulter une réservation par exchangeId")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Réservation trouvée"),
            @ApiResponse(responseCode = "403", description = "Ni participant de l'échange ni administrateur", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Aucune réservation pour cet échange", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/holds/{exchangeId}")
    public HoldResponse getHoldByExchangeId(
            @PathVariable Long exchangeId,
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication
    ) {
        return service.getHoldByExchangeId(exchangeId, jwt.getSubject(), isAdmin(authentication));
    }

    // ---- Escrow ----
    // Le cycle normal est automatique : exchange-service réserve les crédits (OpenFeign, /internal/holds)
    // quand l'enseignant accepte, puis credit-service les libère ou les rembourse en écoutant
    // exchange.completed / exchange.cancelled (RabbitMQ). Seul un administrateur peut intervenir à la main.

    @Operation(summary = "Bloquer des crédits pour un échange (escrow)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Crédits bloqués (escrow)"),
            @ApiResponse(responseCode = "400", description = "Données invalides", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "402", description = "Solde insuffisant", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Ni participant ni administrateur", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Portefeuille introuvable", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Réservation déjà existante ou portefeuille inactif", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/internal/holds")
    @ResponseStatus(HttpStatus.CREATED)
    public HoldResponse reserve(
            @Valid @RequestBody HoldRequest request,
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication
    ) {
        if (!isAdmin(authentication)) {
            String sub = jwt.getSubject();
            if (!sub.equals(request.providerUserId()) && !sub.equals(request.learnerUserId())) {
                throw new SecurityException("Seul un participant ou un administrateur peut réserver ces crédits");
            }
        }
        return service.reserve(request);
    }

    @Operation(summary = "Libérer un blocage et transférer les crédits à l'enseignant")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Crédits transférés à l'enseignant"),
            @ApiResponse(responseCode = "400", description = "eventId manquant", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Réservation introuvable", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Réservation déjà libérée ou remboursée", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/holds/{exchangeId}/release")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public HoldResponse release(
            @PathVariable Long exchangeId,
            @Valid @RequestBody ResolveHoldRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return service.releaseAuthorized(exchangeId, request.eventId(), jwt.getSubject(), true);
    }

    @Operation(summary = "Rembourser un blocage à l'apprenant")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Crédits rendus à l'apprenant"),
            @ApiResponse(responseCode = "400", description = "eventId manquant", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Réservation introuvable", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Réservation déjà libérée ou remboursée", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/holds/{exchangeId}/refund")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public HoldResponse refund(
            @PathVariable Long exchangeId,
            @Valid @RequestBody ResolveHoldRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return service.refundAuthorized(exchangeId, request.eventId(), jwt.getSubject(), true);
    }

    // ---- Endpoints Administration (rôles ADMIN ou credit_admin) ----

    @Operation(summary = "Statistiques globales des crédits (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Statistiques retournées"),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/admin/stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public CreditStatsResponse getCreditStatistics() {
        return service.getCreditStatistics();
    }

    @Operation(summary = "Lister les portefeuilles (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page de portefeuilles"),
            @ApiResponse(responseCode = "400", description = "Pagination invalide", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/admin/wallets")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public Page<WalletResponse> listWallets(
            @RequestParam(required = false) WalletStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return service.listWallets(status, search, page, size);
    }

    @Operation(summary = "Créer un portefeuille pour un utilisateur (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Portefeuille créé"),
            @ApiResponse(responseCode = "400", description = "Données invalides", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Un portefeuille existe déjà pour cet utilisateur", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/admin/wallets")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    @ResponseStatus(HttpStatus.CREATED)
    public WalletResponse createWallet(@Valid @RequestBody CreateWalletRequest request) {
        return service.createWallet(request);
    }

    @Operation(summary = "Consulter le portefeuille d'un utilisateur (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Portefeuille trouvé"),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Portefeuille introuvable", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/admin/wallets/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public WalletResponse getWallet(@PathVariable String userId) {
        return service.getWalletByUserId(userId);
    }

    @Operation(summary = "Historique des transactions d'un utilisateur (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page de transactions"),
            @ApiResponse(responseCode = "400", description = "Filtres ou pagination invalides", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Portefeuille introuvable", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/admin/wallets/{userId}/transactions")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public Page<TransactionResponse> getWalletTransactions(
            @PathVariable String userId,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) Long exchangeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return service.getWalletTransactions(userId, type, exchangeId, startDate, endDate, page, size);
    }

    @Operation(summary = "Modifier le statut d'un portefeuille : ACTIVE, FROZEN, CLOSED (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Statut modifié"),
            @ApiResponse(responseCode = "400", description = "Statut invalide", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Portefeuille introuvable", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PatchMapping("/admin/wallets/{userId}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public WalletResponse updateWalletStatus(
            @PathVariable String userId,
            @Valid @RequestBody WalletStatusRequest request
    ) {
        return service.updateWalletStatus(userId, request.status(), request.reason());
    }

    @Operation(summary = "Clôturer un portefeuille (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Portefeuille clôturé"),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Portefeuille introuvable", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @DeleteMapping("/admin/wallets/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void closeWallet(@PathVariable String userId) {
        service.closeWallet(userId);
    }

    @Operation(summary = "Ajouter des crédits à un portefeuille (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Crédits ajoutés"),
            @ApiResponse(responseCode = "400", description = "Données invalides", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Portefeuille introuvable", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Portefeuille inactif ou opération déjà traitée", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/admin/grants")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public WalletResponse grant(@Valid @RequestBody AdjustmentRequest request) {
        return service.grant(request);
    }

    @Operation(summary = "Créditer un portefeuille par userId (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Portefeuille crédité"),
            @ApiResponse(responseCode = "400", description = "Montant invalide", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Portefeuille introuvable", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Portefeuille inactif", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/admin/wallets/{userId}/topup")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public WalletResponse topup(@PathVariable String userId, @Valid @RequestBody AdminTopupRequest request) {
        return service.topup(userId, request);
    }

    @Operation(summary = "Débiter un portefeuille par userId (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Portefeuille débité"),
            @ApiResponse(responseCode = "400", description = "Montant invalide", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "402", description = "Solde insuffisant", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Portefeuille introuvable", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Portefeuille inactif", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/admin/wallets/{userId}/deduct")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public WalletResponse deduct(@PathVariable String userId, @Valid @RequestBody AdminTopupRequest request) {
        return service.deduct(userId, request);
    }

    private boolean isAdmin(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_credit_admin".equals(a.getAuthority()));
    }
}
