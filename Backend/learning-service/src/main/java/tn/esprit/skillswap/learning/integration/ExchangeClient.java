package tn.esprit.skillswap.learning.integration;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

/**
 * Client OpenFeign vers exchange-service. Le nom est celui enregistre dans Eureka :
 * l'adresse est resolue par le load balancer (equivalent de lb://exchange-service).
 *
 * exchange-service lit l'utilisateur dans le JWT, donc on lui transmet le token de l'apprenant.
 */
@FeignClient(name = "exchange-service", path = "/api/exchanges")
public interface ExchangeClient {

    @GetMapping("/{id}")
    ExchangeView getById(@PathVariable("id") Long id,
                         @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization);
}
