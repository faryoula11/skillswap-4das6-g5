package tn.esprit.skillswap.learning.integration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

/**
 * Le client Feign n'est cree que si la verification aupres de exchange-service est activee.
 * En mode autonome (false, par defaut) c'est NoopExchangeGateway qui repond.
 */
@Configuration
@ConditionalOnProperty(name = "learning.exchange.verify", havingValue = "true")
@EnableFeignClients(clients = ExchangeClient.class)
public class ExchangeFeignConfig {
}
