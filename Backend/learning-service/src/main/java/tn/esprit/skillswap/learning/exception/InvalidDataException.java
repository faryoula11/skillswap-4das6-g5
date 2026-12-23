package tn.esprit.skillswap.learning.exception;

/** 400 : donnees incoherentes detectees par le service (en plus de la validation des annotations). */
public class InvalidDataException extends RuntimeException {

    private final String field;

    public InvalidDataException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
