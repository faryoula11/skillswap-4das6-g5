
package tn.esprit.exchangeservice.Exceptions;

public class SkillServiceUnavailableException
        extends RuntimeException {

    public SkillServiceUnavailableException(
            String message,
            Throwable cause) {
        super(message, cause);
    }
}
