package tn.esprit.skillswap.learning.dto;

import java.util.List;

/** Vue apprenant : meme quiz, mais sans l'indicateur "correct" des options. */
public record QuizTakeResponse(
        Long id,
        Long skillId,
        String title,
        String description,
        int passingScore,
        List<QuestionTake> questions
) {

    public record QuestionTake(Long id, String content, int points, List<OptionTake> options) {
    }

    public record OptionTake(Long id, String label) {
    }
}
