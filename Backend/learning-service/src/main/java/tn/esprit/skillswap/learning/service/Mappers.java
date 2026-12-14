package tn.esprit.skillswap.learning.service;

import tn.esprit.skillswap.learning.dto.AttemptSummary;
import tn.esprit.skillswap.learning.dto.BadgeResponse;
import tn.esprit.skillswap.learning.dto.CertificateResponse;
import tn.esprit.skillswap.learning.dto.ProgressResponse;
import tn.esprit.skillswap.learning.dto.QuizResponse;
import tn.esprit.skillswap.learning.dto.QuizSummary;
import tn.esprit.skillswap.learning.dto.QuizTakeResponse;
import tn.esprit.skillswap.learning.dto.UserBadgeResponse;
import tn.esprit.skillswap.learning.model.AnswerOption;
import tn.esprit.skillswap.learning.model.Attempt;
import tn.esprit.skillswap.learning.model.Badge;
import tn.esprit.skillswap.learning.model.Certificate;
import tn.esprit.skillswap.learning.model.Progress;
import tn.esprit.skillswap.learning.model.Question;
import tn.esprit.skillswap.learning.model.Quiz;
import tn.esprit.skillswap.learning.model.UserBadge;

/**
 * Entite -> DTO. A appeler a l'interieur d'une methode @Transactional (les listes sont chargees a la demande).
 */
final class Mappers {

    private Mappers() {
    }

    static QuizResponse toResponse(Quiz quiz) {
        return new QuizResponse(quiz.getId(), quiz.getSkillId(), quiz.getTitle(), quiz.getDescription(),
                quiz.getPassingScore(), quiz.getStatus(), quiz.getCreatedBy(), quiz.getCreatedAt(),
                quiz.getQuestions().stream().map(Mappers::toResponse).toList());
    }

    static QuizResponse.QuestionResponse toResponse(Question question) {
        return new QuizResponse.QuestionResponse(question.getId(), question.getContent(), question.getPoints(),
                question.getOptions().stream().map(Mappers::toResponse).toList());
    }

    static QuizResponse.OptionResponse toResponse(AnswerOption option) {
        return new QuizResponse.OptionResponse(option.getId(), option.getLabel(), option.isCorrect());
    }

    static QuizTakeResponse toTake(Quiz quiz) {
        return new QuizTakeResponse(quiz.getId(), quiz.getSkillId(), quiz.getTitle(), quiz.getDescription(),
                quiz.getPassingScore(),
                quiz.getQuestions().stream()
                        .map(q -> new QuizTakeResponse.QuestionTake(q.getId(), q.getContent(), q.getPoints(),
                                q.getOptions().stream()
                                        .map(o -> new QuizTakeResponse.OptionTake(o.getId(), o.getLabel()))
                                        .toList()))
                        .toList());
    }

    static QuizSummary toSummary(Quiz quiz) {
        return new QuizSummary(quiz.getId(), quiz.getSkillId(), quiz.getTitle(), quiz.getStatus(),
                quiz.getPassingScore(), quiz.getQuestions().size());
    }

    static BadgeResponse toResponse(Badge badge) {
        return new BadgeResponse(badge.getId(), badge.getCode(), badge.getName(), badge.getDescription(),
                badge.getMinScore());
    }

    static UserBadgeResponse toResponse(UserBadge userBadge) {
        return new UserBadgeResponse(userBadge.getId(), toResponse(userBadge.getBadge()), userBadge.getSkillId(),
                userBadge.getAwardedAt());
    }

    static ProgressResponse toResponse(Progress progress) {
        return new ProgressResponse(progress.getSkillId(), progress.getBestScore(), progress.getAttemptsCount(),
                progress.getStatus(), progress.getValidatedAt());
    }

    static CertificateResponse toResponse(Certificate c) {
        return new CertificateResponse(c.getId(), c.getCode(), c.getSkillId(), c.getSkillName(), c.getAttemptId(),
                c.getExchangeId(), c.getScore(), c.getBadgeCode(), c.getStatus(), c.getIssuedAt(), c.getRevokedAt(),
                c.getRevocationReason());
    }

    static AttemptSummary toSummary(Attempt attempt) {
        return new AttemptSummary(attempt.getId(), attempt.getQuiz().getId(), attempt.getQuiz().getSkillId(),
                attempt.getScore(), attempt.isPassed(), attempt.getTakenAt());
    }
}
