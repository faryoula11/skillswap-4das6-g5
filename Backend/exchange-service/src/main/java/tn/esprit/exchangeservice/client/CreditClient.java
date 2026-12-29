
package tn.esprit.exchangeservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.math.BigDecimal;

@FeignClient(name = "credit-service")
public interface CreditClient {

    @GetMapping("/api/credits/me")
    void ensureMyWallet(
            @RequestHeader("Authorization") String authorization
    );

    @PostMapping("/api/credits/internal/holds")
    void reserveCredits(
            @RequestHeader("Authorization") String authorization,
            @RequestBody HoldRequest request
    );

    record HoldRequest(
            Long exchangeId,
            String learnerUserId,
            String providerUserId,
            BigDecimal amount,
            String eventId
    ) {}
}
