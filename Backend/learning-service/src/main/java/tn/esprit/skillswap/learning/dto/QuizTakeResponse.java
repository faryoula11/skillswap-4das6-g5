package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Vue apprenant : meme quiz, mais sans l'indicateur "correct" des options. */
public record QuizTakeResponse(
        @Schema(description = "Identifiant", example = "1")
        Long id,
        @Schema(description = "Competence (id dans skill-service)", example = "10")
        Long skillId,
        @Schema(description = "Titre du quiz", example = "Bases de Java")
        String title,
        @Schema(description = "Description du quiz", example = "Questions sur la JVM et les collections")
        String description,
        @Schema(description = "Score minimum pour reussir, en %", example = "70")
        int passingScore,
        List<QuestionTake> questions
) {

    public record QuestionTake(
            @Schema(description = "Identifiant", example = "1")
            Long id,
            @Schema(description = "Enonce", example = "Que signifie JVM ?")
            String content,
            @Schema(description = "Points de la question (1 a 10)", example = "1")
            int points,
            List<OptionTake> options
    ) {
    }

    public record OptionTake(
            @Schema(description = "Identifiant", example = "1")
            Long id,
            @Schema(description = "Libelle de l'option", example = "Java Virtual Machine")
            String label
    ) {
    }
}
