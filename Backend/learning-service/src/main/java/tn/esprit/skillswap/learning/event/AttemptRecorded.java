package tn.esprit.skillswap.learning.event;

/** Evenement interne (jamais envoye a RabbitMQ) : une tentative de quiz vient d'etre enregistree. */
public record AttemptRecorded(boolean passed) {
}
