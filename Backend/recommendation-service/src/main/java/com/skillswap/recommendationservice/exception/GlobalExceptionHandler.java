package com.skillswap.recommendationservice.exception;

import com.skillswap.recommendationservice.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.neo4j.driver.exceptions.ServiceUnavailableException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler({IllegalArgumentException.class, MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handleBadRequest(Exception ex, HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, "Requête invalide", ex.getMessage(), request);
    }

    @ExceptionHandler({ServiceUnavailableException.class, DataAccessResourceFailureException.class})
    public ResponseEntity<ErrorResponse> handleNeo4jUnavailable(Exception ex, HttpServletRequest request) {
        return problem(
            HttpStatus.SERVICE_UNAVAILABLE,
            "Base graphe Neo4j indisponible",
            "Impossible de joindre l'instance Neo4j (vérifiez que Neo4j est démarré sur bolt://localhost:7687 ou configurez NEO4J_URI).",
            request
        );
    }

    private ResponseEntity<ErrorResponse> problem(HttpStatus status, String title, String detail, HttpServletRequest request) {
        ErrorResponse body = new ErrorResponse(status.value(), title, detail, request.getRequestURI());
        return ResponseEntity.status(status)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(body);
    }
}
