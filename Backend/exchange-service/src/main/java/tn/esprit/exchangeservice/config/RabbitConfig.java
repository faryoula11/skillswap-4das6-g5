package tn.esprit.exchangeservice.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Relais outbox planifié. Aucune déclaration automatique à la connexion : RabbitTopology vérifie l'exchange,
 * les files et les bindings juste avant chaque publication, et une erreur bloque l'événement, pas le service.
 */
@Configuration
@EnableScheduling
public class RabbitConfig {
}
