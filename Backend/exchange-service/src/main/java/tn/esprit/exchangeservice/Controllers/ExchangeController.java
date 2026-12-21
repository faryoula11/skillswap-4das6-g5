
package tn.esprit.exchangeservice.Controllers;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.dto.CreateExchangeRequest;
import tn.esprit.exchangeservice.dto.ExchangeResponse;
import tn.esprit.exchangeservice.Services.ExchangeService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import tn.esprit.exchangeservice.dto.CreateSecureExchangeRequest;
import tn.esprit.exchangeservice.dto.ExchangeStatisticsResponse;


import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

import org.springframework.data.domain.Page;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import java.util.List;

@RestController
@RequestMapping("/api/exchanges")
public class ExchangeController {

    private final ExchangeService exchangeService;

    public ExchangeController(ExchangeService exchangeService) {
        this.exchangeService = exchangeService;
    }


    private ExchangeResponse toResponse(Exchange exchange) {
        return new ExchangeResponse(
                exchange.getId(),
                exchange.getRequesterId(),
                exchange.getReceiverId(),
                exchange.getSkillId(),
                exchange.getStatus(),
                exchange.getCreatedAt(),
                exchange.getCompletedAt(),
                exchange.getRequesterKeycloakId(),
                exchange.getReceiverKeycloakId()
        );
    }

    @PostMapping
    public ResponseEntity<ExchangeResponse> create(
            @RequestBody CreateSecureExchangeRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        Exchange exchange = exchangeService.createSecureExchange(
                jwt.getSubject(),
                request.getReceiverKeycloakId(),
                request.getSkillId(),
                "Bearer " + jwt.getTokenValue()
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(toResponse(exchange));
    }


    @GetMapping("/{id}")
    public ExchangeResponse getById(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return toResponse(
                exchangeService.getSecureExchangeById(
                        id,
                        jwt.getSubject()
                )
        );
    }



    @GetMapping("/my")
    public List<ExchangeResponse> getMyExchanges(
            @AuthenticationPrincipal Jwt jwt) {

        return exchangeService
                .getMySecureExchanges(jwt.getSubject())
                .stream()
                .map(this::toResponse)
                .toList();
    }


    @PatchMapping("/{id}/accept")
    public ExchangeResponse accept(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return toResponse(
                exchangeService.acceptSecureExchange(
                        id,
                        jwt.getSubject(),
                        "Bearer " + jwt.getTokenValue()
                )
        );
    }



    @PatchMapping("/{id}/reject")
    public ExchangeResponse reject(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return toResponse(
                exchangeService.rejectSecureExchange(
                        id,
                        jwt.getSubject()
                )
        );
    }



    @PatchMapping("/{id}/cancel")
    public ExchangeResponse cancel(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return toResponse(
                exchangeService.cancelSecureExchange(
                        id,
                        jwt.getSubject()
                )
        );
    }

    @PatchMapping("/{id}/complete")
    public ExchangeResponse complete(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt) {

        return toResponse(
                exchangeService.completeSecureExchange(
                        id,
                        jwt.getSubject()
                )
        );
    }


    @GetMapping("/statistics/my")
    public ExchangeStatisticsResponse getMyStatistics(
            @AuthenticationPrincipal Jwt jwt) {

        return exchangeService.getMyStatistics(
                jwt.getSubject()
        );
    }



    @GetMapping("/history")
    public Page<ExchangeResponse> getMyHistory(
            @AuthenticationPrincipal Jwt jwt,

            @RequestParam(required = false)
            ExchangeStatus status,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate startDate,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate endDate,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "10")
            int size) {

        return exchangeService.getMyExchangeHistory(
                jwt.getSubject(),
                status,
                startDate,
                endDate,
                page,
                size
        ).map(this::toResponse);
    }

}
