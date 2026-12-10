package tn.esprit.skillswap.learning.exception;

import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Transforme toutes les erreurs en Problem Details (RFC 7807).
 * Pour les erreurs de saisie (400) et les conflits (409), la propriete "errors"
 * contient {champ: message} : le front l'affiche sous chaque champ.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        // "Obligatoire" d'abord : un champ vide doit afficher ce message, pas celui de la taille minimale.
        ex.getBindingResult().getFieldErrors().stream()
                .sorted(Comparator.comparing((FieldError fe) -> !"NotBlank".equals(fe.getCode())))
                .forEach(fe -> {
                    String field = fe.getField().replaceAll("\\[.*]", "");
                    errors.putIfAbsent(field, fe.getDefaultMessage());
                });
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Donnees invalides",
                "Certains champs sont invalides.");
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(InvalidDataException.class)
    public ProblemDetail handleInvalidData(InvalidDataException ex) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Donnees invalides", ex.getMessage());
        problem.setProperty("errors", Map.of(ex.getField(), ex.getMessage()));
        return problem;
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ProblemDetail handleDuplicate(DuplicateResourceException ex) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "Deja existant", ex.getMessage());
        problem.setProperty("errors", Map.of(ex.getField(), ex.getMessage()));
        return problem;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleIntegrity(DataIntegrityViolationException ex) {
        // Filet de securite : contrainte d'unicite ou donnees encore reliees a d'autres lignes.
        return problem(HttpStatus.CONFLICT, "Conflit de donnees",
                "L'operation viole une contrainte (doublon ou donnees liees).");
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail handleBusinessRule(BusinessRuleException ex) {
        return problem(HttpStatus.CONFLICT, "Regle metier", ex.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Introuvable", ex.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ProblemDetail handleForbidden(ForbiddenException ex) {
        return problem(HttpStatus.FORBIDDEN, "Acces interdit", ex.getMessage());
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ProblemDetail handleMissingHeader(MissingRequestHeaderException ex) {
        // Derriere la Gateway, X-User-Id est ajoute a partir du JWT ; sans lui l'appelant n'est pas authentifie.
        return problem(HttpStatus.UNAUTHORIZED, "Non authentifie",
                "L'en-tete '" + ex.getHeaderName() + "' est obligatoire.");
    }

    @ExceptionHandler({ConstraintViolationException.class, HandlerMethodValidationException.class})
    public ProblemDetail handleParams(Exception ex) {
        return problem(HttpStatus.BAD_REQUEST, "Parametres invalides",
                "Parametres de requete invalides (page >= 0, 1 <= size <= 100).");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Parametre invalide",
                "La valeur du parametre '" + ex.getName() + "' est invalide.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadable(HttpMessageNotReadableException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Corps de requete invalide",
                "Le JSON envoye est mal forme.");
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
