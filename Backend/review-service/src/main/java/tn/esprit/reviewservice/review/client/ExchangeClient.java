package tn.esprit.reviewservice.review.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "exchange-service")
public interface ExchangeClient {

    @GetMapping("/api/exchanges/{id}")
    ExchangeDto getById(@PathVariable("id") Long id);
}