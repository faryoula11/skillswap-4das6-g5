package tn.esprit.exchangeservice.Exceptions;

public class CreditServiceUnavailableException extends RuntimeException {

    public CreditServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
