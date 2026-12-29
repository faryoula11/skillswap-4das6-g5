package tn.esprit.skillswap.learning.util;

import tn.esprit.skillswap.learning.model.AnswerOption;
import tn.esprit.skillswap.learning.model.Question;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Correction automatique des QCM (logique pure, sans Spring ni base : facile a tester).
 * Une question est juste si l'ensemble des options choisies est exactement l'ensemble des bonnes options.
 * Le score est le pourcentage de points obtenus, arrondi a l'entier le plus proche.
 */
public final class ScoreCalculator {

    private ScoreCalculator() {
    }

    public record Result(int earnedPoints, int totalPoints, int score, int correctCount,
                         Map<Long, Boolean> perQuestion) {
    }

    public static Result compute(List<Question> questions, Map<Long, Set<Long>> answers) {
        int total = 0;
        int earned = 0;
        int correctCount = 0;
        Map<Long, Boolean> perQuestion = new LinkedHashMap<>();

        for (Question question : questions) {
            total += question.getPoints();
            Set<Long> expected = question.getOptions().stream()
                    .filter(AnswerOption::isCorrect)
                    .map(AnswerOption::getId)
                    .collect(Collectors.toSet());
            Set<Long> given = answers.getOrDefault(question.getId(), Set.of());
            boolean correct = !expected.isEmpty() && expected.equals(given);
            perQuestion.put(question.getId(), correct);
            if (correct) {
                earned += question.getPoints();
                correctCount++;
            }
        }

        int score = total == 0 ? 0 : (int) Math.round(earned * 100.0 / total);
        return new Result(earned, total, score, correctCount, perQuestion);
    }
}
