package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Page;

import java.util.List;

/** Reponse paginee stable (on n'expose pas directement l'objet Page de Spring). */
public record PageResponse<T>(
        List<T> content,
        @Schema(description = "Numero de page, a partir de 0", example = "0")
        int page,
        @Schema(description = "Taille de la page", example = "10")
        int size,
        @Schema(description = "Nombre total d'elements", example = "1")
        long totalElements,
        @Schema(description = "Nombre total de pages", example = "1")
        int totalPages
) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
