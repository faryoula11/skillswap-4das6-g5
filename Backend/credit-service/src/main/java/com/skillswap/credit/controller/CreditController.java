package com.skillswap.credit.controller;

import com.skillswap.credit.dto.*;
import com.skillswap.credit.enums.TransactionType;
import com.skillswap.credit.service.CreditService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/credits")
public class CreditController {
    private final CreditService service;
    public CreditController(CreditService service) { this.service = service; }

    @GetMapping("/me")
    public WalletResponse getMyWallet(@AuthenticationPrincipal Jwt jwt) {
        return service.myWallet(jwt.getSubject());
    }

    @GetMapping("/me/transactions")
    public Page<TransactionResponse> myTransactions(@AuthenticationPrincipal Jwt jwt,
                                                    @RequestParam(required = false) TransactionType type,
                                                    @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.myTransactions(jwt.getSubject(), type, page, size);
    }

    @GetMapping("/me/holds")
    public List<HoldResponse> myHolds(@AuthenticationPrincipal Jwt jwt) {
        return service.myHolds(jwt.getSubject());
    }

    // No public balance-mutation endpoints: require a dedicated Keycloak realm role.
    @PostMapping("/admin/grants")
    @PreAuthorize("hasRole('credit_admin')")
    public WalletResponse grant(@Valid @RequestBody AdjustmentRequest request) {
        return service.grant(request);
    }

    @PostMapping("/internal/holds")
    @PreAuthorize("hasRole('credit_admin')")
    @ResponseStatus(HttpStatus.CREATED)
    public HoldResponse reserve(@Valid @RequestBody HoldRequest request) {
        return service.reserve(request);
    }

    @PostMapping("/internal/holds/{exchangeId}/release")
    @PreAuthorize("hasRole('credit_admin')")
    public HoldResponse release(@PathVariable Long exchangeId, @Valid @RequestBody ResolveHoldRequest request) {
        return service.release(exchangeId, request.eventId());
    }

    @PostMapping("/internal/holds/{exchangeId}/refund")
    @PreAuthorize("hasRole('credit_admin')")
    public HoldResponse refund(@PathVariable Long exchangeId, @Valid @RequestBody ResolveHoldRequest request) {
        return service.refund(exchangeId, request.eventId());
    }
}
