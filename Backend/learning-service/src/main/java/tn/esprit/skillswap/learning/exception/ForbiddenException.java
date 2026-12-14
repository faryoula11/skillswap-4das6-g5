package tn.esprit.skillswap.learning.exception;

/** 403 : l'utilisateur est identifie mais n'a pas le droit d'effectuer l'action. */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
