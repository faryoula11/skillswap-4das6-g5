package tn.esprit.skillswap.learning.exception;

/** 409 : la ressource existe deja (ex : code de badge). */
public class DuplicateResourceException extends RuntimeException {

    private final String field;

    public DuplicateResourceException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
