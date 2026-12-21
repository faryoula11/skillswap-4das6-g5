package com.skillswap.forumservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import com.skillswap.forumservice.dto.ExchangeDto;

/**
 * 2e appel synchrone : vers exchange-service (OpenFeign).
 * Le JWT du membre est transmis (FeignConfig) : exchange-service vérifie lui aussi
 * que le membre participe à l'échange.
 * Pour tester sans Eureka : app.exchange-service.url=http://localhost:8083
 */
@FeignClient(name = "exchange-service", url = "${app.exchange-service.url:}", configuration = FeignConfig.class)
public interface ExchangeClient {

    @GetMapping("/api/exchanges/{id}")
    ExchangeDto getExchange(@PathVariable("id") Long id);
}
