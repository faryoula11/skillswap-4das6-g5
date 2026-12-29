package com.skillswap.credit.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Gestionnaire global des exceptions au format Problem Details (RFC 7807).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(InsufficientCreditsException.class)
    public ProblemDetail handleInsufficientCredits(InsufficientCreditsException ex, HttpServletRequest req) {
        ProblemDetail problem = buildProblem(HttpStatus.PAYMENT_REQUIRED, "Solde de crédits insuffisant",
                ex.getMessage(), "insufficient-credits", req);
        problem.setProperty("errorCode", "INSUFFICIENT_CREDITS");
        return problem;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.NOT_FOUND, "Ressource introuvable",
                ex.getMessage(), "resource-not-found", req);
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.CONFLICT, "Conflit métier",
                ex.getMessage(), "conflict", req);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.CONFLICT, "Conflit de concurrence",
                "Le portefeuille a été modifié simultanément, veuillez réessayer", "optimistic-lock-conflict", req);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.CONFLICT, "Contrainte d'intégrité violée",
                "Opération en conflit avec une donnée existante", "data-integrity-conflict", req);
    }

    @ExceptionHandler({SecurityException.class, AccessDeniedException.class, AuthorizationDeniedException.class})
    public ProblemDetail handleForbidden(Exception ex, HttpServletRequest req) {
        return buildProblem(HttpStatus.FORBIDDEN, "Accès interdit",
                ex.getMessage() != null ? ex.getMessage() : "Droits insuffisants pour cette opération",
                "forbidden", req);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        ProblemDetail problem = buildProblem(HttpStatus.BAD_REQUEST, "Requête invalide",
                "Les données fournies ne respectent pas les règles de validation", "validation-error", req);
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest req) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getConstraintViolations().forEach(v -> {
            String path = v.getPropertyPath().toString();
            int lastDot = path.lastIndexOf('.');
            String field = lastDot >= 0 ? path.substring(lastDot + 1) : path;
            errors.putIfAbsent(field, v.getMessage());
        });
        ProblemDetail problem = buildProblem(HttpStatus.BAD_REQUEST, "Paramètres invalides",
                "Un ou plusieurs paramètres sont invalides", "validation-error", req);
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler({
            IllegalArgumentException.class,
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class
    })
    public ProblemDetail handleBadRequest(Exception ex, HttpServletRequest req) {
        String detail = ex instanceof MethodArgumentTypeMismatchException mismatch
                ? "Paramètre invalide : " + mismatch.getName()
                : ex instanceof HttpMessageNotReadableException
                ? "Corps de requête JSON invalide ou mal formé"
                : ex.getMessage();
        return buildProblem(HttpStatus.BAD_REQUEST, "Requête invalide", detail, "bad-request", req);
    }

    private ProblemDetail buildProblem(HttpStatus status, String title, String detail, String code, HttpServletRequest req) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create("https://skillswap.com/errors/" + code));
        if (req != null) {
            problem.setInstance(URI.create(req.getRequestURI()));
        }
        problem.setProperty("timestamp", Instant.now().toString());
        return problem;
    }
}
