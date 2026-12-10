package tn.esprit.skillswap.learning;

import org.junit.jupiter.api.Test;
import tn.esprit.skillswap.learning.model.AnswerOption;
import tn.esprit.skillswap.learning.model.Question;
import tn.esprit.skillswap.learning.util.ScoreCalculator;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Test unitaire pur (sans Spring ni base) de la correction automatique. */
class ScoreCalculatorTest {

    private Question question(long id, int points, long... correctIds) {
        Question q = new Question();
        q.setId(id);
        q.setPoints(points);
        Set<Long> correct = new java.util.HashSet<>();
        for (long c : correctIds) {
            correct.add(c);
        }
        // options 1..4 de la question : ids = id*10 + 1..4
        for (int i = 1; i <= 4; i++) {
            AnswerOption o = new AnswerOption("opt" + i, correct.contains(id * 10 + i));
            o.setId(id * 10 + i);
            q.addOption(o);
        }
        return q;
    }

    @Test
    void allCorrectGives100() {
        List<Question> qs = List.of(question(1, 1, 11), question(2, 1, 22));
        var result = ScoreCalculator.compute(qs, Map.of(1L, Set.of(11L), 2L, Set.of(22L)));
        assertEquals(100, result.score());
        assertEquals(2, result.correctCount());
    }

    @Test
    void halfCorrectGives50() {
        List<Question> qs = List.of(question(1, 1, 11), question(2, 1, 22));
        var result = ScoreCalculator.compute(qs, Map.of(1L, Set.of(11L), 2L, Set.of(21L)));
        assertEquals(50, result.score());
        assertTrue(result.perQuestion().get(1L));
        assertFalse(result.perQuestion().get(2L));
    }

    @Test
    void pointsAreWeighted() {
        // 3 points bien repondus sur 4 => 75 %
        List<Question> qs = List.of(question(1, 3, 11), question(2, 1, 22));
        var result = ScoreCalculator.compute(qs, Map.of(1L, Set.of(11L), 2L, Set.of(21L)));
        assertEquals(75, result.score());
    }

    @Test
    void multipleAnswersMustMatchExactly() {
        List<Question> qs = List.of(question(1, 1, 11, 12));
        assertEquals(100, ScoreCalculator.compute(qs, Map.of(1L, Set.of(11L, 12L))).score());
        assertEquals(0, ScoreCalculator.compute(qs, Map.of(1L, Set.of(11L))).score());
        assertEquals(0, ScoreCalculator.compute(qs, Map.of(1L, Set.of(11L, 12L, 13L))).score());
    }

    @Test
    void unansweredQuestionIsWrong() {
        List<Question> qs = List.of(question(1, 1, 11), question(2, 1, 22));
        var result = ScoreCalculator.compute(qs, Map.of(1L, Set.of(11L)));
        assertEquals(50, result.score());
    }

    @Test
    void thresholdRoundingIsNearestInteger() {
        // 2 sur 3 = 66,67 % -> 67
        List<Question> qs = List.of(question(1, 1, 11), question(2, 1, 22), question(3, 1, 33));
        var result = ScoreCalculator.compute(qs, Map.of(1L, Set.of(11L), 2L, Set.of(22L), 3L, Set.of(31L)));
        assertEquals(67, result.score());
    }
}
