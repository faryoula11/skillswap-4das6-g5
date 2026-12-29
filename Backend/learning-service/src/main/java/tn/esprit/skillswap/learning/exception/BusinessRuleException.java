package tn.esprit.skillswap.learning.exception;

/** 409 : l'operation est refusee par une regle metier (mauvais statut, limite atteinte...). */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
