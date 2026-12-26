package com.skillswap.credit.controller;

import com.skillswap.credit.dto.*;
import com.skillswap.credit.enums.HoldStatus;
import com.skillswap.credit.enums.TransactionType;
import com.skillswap.credit.enums.WalletStatus;
import com.skillswap.credit.service.CreditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/credits")
@Tag(name = "Crédits & Portefeuille", description = "Gestion des portefeuilles de crédits-temps, réservations (escrow) et transactions")
public class CreditController {

    private final CreditService service;

    public CreditController(CreditService service) {
        this.service = service;
    }

    // ---- Endpoints Membre connecté ----

    @Operation(summary = "Consulter ou initialiser mon portefeuille", description = "Retourne le portefeuille de l'utilisateur connecté (ou le crée avec le bonus de bienvenue)")
    @GetMapping("/me")
    public WalletResponse getMyWallet(@AuthenticationPrincipal Jwt jwt) {
        return service.myWallet(jwt.getSubject());
    }

    @Operation(summary = "Résumé complet de mon portefeuille", description = "Inclut solde disponible, crédits bloqués en escrow, seuil de solde faible et statistiques")
    @GetMapping("/me/summary")
    public WalletSummaryResponse getMyWalletSummary(@AuthenticationPrincipal Jwt jwt) {
        return service.myWalletSummary(jwt.getSubject());
    }

    @Operation(summary = "Vérifier si mon solde couvre un montant donné")
    @GetMapping("/me/check")
    public BalanceCheckResponse checkMyBalance(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam java.math.BigDecimal amount
    ) {
        return service.checkMyBalance(jwt.getSubject(), amount);
    }

    @Operation(summary = "Historique paginé de mes transactions")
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
    @GetMapping("/me/holds")
    public List<HoldResponse> myHolds(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) HoldStatus status
    ) {
        return service.myHolds(jwt.getSubject(), status);
    }

    @Operation(summary = "Consulter une réservation par exchangeId")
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
            @ApiResponse(responseCode = "201", description = "Crédits réservés"),
            @ApiResponse(responseCode = "402", description = "Solde insuffisant"),
            @ApiResponse(responseCode = "403", description = "Accès interdit"),
            @ApiResponse(responseCode = "404", description = "Portefeuille introuvable"),
            @ApiResponse(responseCode = "409", description = "Conflit (hold déjà existant ou portefeuille inactif)")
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
    @GetMapping("/admin/stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public CreditStatsResponse getCreditStatistics() {
        return service.getCreditStatistics();
    }

    @Operation(summary = "Lister les portefeuilles (ADMIN)")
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
    @PostMapping("/admin/wallets")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    @ResponseStatus(HttpStatus.CREATED)
    public WalletResponse createWallet(@Valid @RequestBody CreateWalletRequest request) {
        return service.createWallet(request);
    }

    @Operation(summary = "Consulter le portefeuille d'un utilisateur (ADMIN)")
    @GetMapping("/admin/wallets/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public WalletResponse getWallet(@PathVariable String userId) {
        return service.getWalletByUserId(userId);
    }

    @Operation(summary = "Historique des transactions d'un utilisateur (ADMIN)")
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
    @PatchMapping("/admin/wallets/{userId}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public WalletResponse updateWalletStatus(
            @PathVariable String userId,
            @Valid @RequestBody WalletStatusRequest request
    ) {
        return service.updateWalletStatus(userId, request.status(), request.reason());
    }

    @Operation(summary = "Clôturer un portefeuille (ADMIN)")
    @DeleteMapping("/admin/wallets/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void closeWallet(@PathVariable String userId) {
        service.closeWallet(userId);
    }

    @Operation(summary = "Ajouter des crédits à un portefeuille (ADMIN)")
    @PostMapping("/admin/grants")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public WalletResponse grant(@Valid @RequestBody AdjustmentRequest request) {
        return service.grant(request);
    }

    @Operation(summary = "Créditer un portefeuille par userId (ADMIN)")
    @PostMapping("/admin/wallets/{userId}/topup")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public WalletResponse topup(@PathVariable String userId, @Valid @RequestBody AdminTopupRequest request) {
        return service.topup(userId, request);
    }

    @Operation(summary = "Débiter un portefeuille par userId (ADMIN)")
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
