package tn.esprit.skillswap.learning.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.skillswap.learning.dto.AttemptRequest;
import tn.esprit.skillswap.learning.dto.AttemptResponse;
import tn.esprit.skillswap.learning.dto.AttemptSummary;
import tn.esprit.skillswap.learning.dto.BadgeResponse;
import tn.esprit.skillswap.learning.dto.PageResponse;
import tn.esprit.skillswap.learning.event.AttemptRecorded;
import tn.esprit.skillswap.learning.event.LearningEvent;
import tn.esprit.skillswap.learning.exception.BusinessRuleException;
import tn.esprit.skillswap.learning.exception.ForbiddenException;
import tn.esprit.skillswap.learning.exception.InvalidDataException;
import tn.esprit.skillswap.learning.exception.ResourceNotFoundException;
import tn.esprit.skillswap.learning.integration.ExchangeGateway;
import tn.esprit.skillswap.learning.model.Attempt;
import tn.esprit.skillswap.learning.model.AttemptAnswer;
import tn.esprit.skillswap.learning.model.Badge;
import tn.esprit.skillswap.learning.model.Progress;
import tn.esprit.skillswap.learning.model.ProgressStatus;
import tn.esprit.skillswap.learning.model.Question;
import tn.esprit.skillswap.learning.model.Quiz;
import tn.esprit.skillswap.learning.model.QuizStatus;
import tn.esprit.skillswap.learning.model.UserBadge;
import tn.esprit.skillswap.learning.repository.AttemptRepository;
import tn.esprit.skillswap.learning.repository.BadgeRepository;
import tn.esprit.skillswap.learning.repository.ProgressRepository;
import tn.esprit.skillswap.learning.repository.QuizRepository;
import tn.esprit.skillswap.learning.repository.UserBadgeRepository;
import tn.esprit.skillswap.learning.util.ScoreCalculator;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Coeur du service : passer un quiz.
 * 1) controles (quiz publie, limite de tentatives, echange termine)  2) correction automatique
 * 3) enregistrement de la tentative  4) mise a jour de la progression  5) badge  6) evenements.
 */
@Service
public class AttemptService {

    private final QuizRepository quizzes;
    private final AttemptRepository attempts;
    private final ProgressRepository progressRepository;
    private final BadgeRepository badges;
    private final UserBadgeRepository userBadges;
    private final ExchangeGateway exchangeGateway;
    private final ApplicationEventPublisher events;
    private final AttemptRules rules;

    public AttemptService(QuizRepository quizzes,
                          AttemptRepository attempts,
                          ProgressRepository progressRepository,
                          BadgeRepository badges,
                          UserBadgeRepository userBadges,
                          ExchangeGateway exchangeGateway,
                          ApplicationEventPublisher events,
                          AttemptRules rules) {
        this.quizzes = quizzes;
        this.attempts = attempts;
        this.progressRepository = progressRepository;
        this.badges = badges;
        this.userBadges = userBadges;
        this.exchangeGateway = exchangeGateway;
        this.events = events;
        this.rules = rules;
    }

    @Transactional
    public AttemptResponse submit(Long quizId, AttemptRequest request, String learnerId) {
        Quiz quiz = quizzes.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz " + quizId + " introuvable"));

        // 1) controles
        if (quiz.getStatus() != QuizStatus.PUBLISHED) {
            throw new BusinessRuleException("Ce quiz n'est pas publie.");
        }
        int maxAttempts = rules.maxPerQuiz();
        if (attempts.countByQuizIdAndLearnerId(quizId, learnerId) >= maxAttempts) {
            throw new BusinessRuleException("Nombre maximal de tentatives atteint (" + maxAttempts + ").");
        }
        if (request.exchangeId() != null
                && !exchangeGateway.isCompletedByLearner(request.exchangeId(), learnerId, quiz.getSkillId())) {
            throw new BusinessRuleException(
                    "L'echange " + request.exchangeId() + " n'est pas termine, ne porte pas sur cette competence ou vous n'en etes pas l'apprenant.");
        }

        Set<Long> quizQuestionIds = quiz.getQuestions().stream().map(Question::getId).collect(Collectors.toSet());
        Map<Long, Set<Long>> answers = new HashMap<>();
        for (AttemptRequest.AnswerRequest answer : request.answers()) {
            if (!quizQuestionIds.contains(answer.questionId())) {
                throw new InvalidDataException("answers",
                        "La question " + answer.questionId() + " n'appartient pas a ce quiz.");
            }
            if (answers.putIfAbsent(answer.questionId(), answer.selectedOptionIds()) != null) {
                throw new InvalidDataException("answers",
                        "La question " + answer.questionId() + " est repondue deux fois.");
            }
        }

        // 2) correction automatique
        ScoreCalculator.Result result = ScoreCalculator.compute(quiz.getQuestions(), answers);
        boolean passed = result.score() >= quiz.getPassingScore();

        // 3) enregistrement de la tentative
        Attempt attempt = new Attempt();
        attempt.setQuiz(quiz);
        attempt.setLearnerId(learnerId);
        attempt.setExchangeId(request.exchangeId());
        attempt.setScore(result.score());
        attempt.setPassed(passed);
        for (Question question : quiz.getQuestions()) {
            AttemptAnswer answer = new AttemptAnswer();
            answer.setQuestionId(question.getId());
            answer.setCorrect(result.perQuestion().get(question.getId()));
            answer.setSelectedOptionIds(new HashSet<>(answers.getOrDefault(question.getId(), Set.of())));
            attempt.addAnswer(answer);
        }
        attempts.save(attempt);

        // 4) progression de l'apprenant pour cette competence
        Progress progress = progressRepository.findByLearnerIdAndSkillId(learnerId, quiz.getSkillId())
                .orElseGet(() -> {
                    Progress created = new Progress();
                    created.setLearnerId(learnerId);
                    created.setSkillId(quiz.getSkillId());
                    return created;
                });
        progress.setAttemptsCount(progress.getAttemptsCount() + 1);
        progress.setBestScore(Math.max(progress.getBestScore(), result.score()));
        if (passed && progress.getStatus() != ProgressStatus.VALIDATED) {
            progress.setStatus(ProgressStatus.VALIDATED);
            progress.setValidatedAt(Instant.now());
        }
        progressRepository.save(progress);

        // 5) badge + 6) evenements (publies apres le commit)
        events.publishEvent(new AttemptRecorded(passed));
        BadgeResponse awarded = null;
        if (passed) {
            events.publishEvent(LearningEvent.of("assessment.passed", Map.of(
                    "attemptId", attempt.getId(),
                    "learnerId", learnerId,
                    "skillId", quiz.getSkillId(),
                    "quizId", quiz.getId(),
                    "score", result.score())));
            awarded = awardBadge(learnerId, quiz, attempt, result.score());
        }

        return new AttemptResponse(attempt.getId(), quiz.getId(), quiz.getSkillId(), result.score(), passed,
                quiz.getPassingScore(), result.correctCount(), quiz.getQuestions().size(),
                progress.getStatus() == ProgressStatus.VALIDATED, awarded,
                quiz.getQuestions().stream()
                        .map(q -> new AttemptResponse.QuestionResult(q.getId(), result.perQuestion().get(q.getId())))
                        .toList(),
                attempt.getTakenAt());
    }

    @Transactional(readOnly = true)
    public PageResponse<AttemptSummary> myAttempts(String learnerId, int page, int size) {
        return PageResponse.from(
                attempts.findByLearnerIdOrderByTakenAtDesc(learnerId, PageRequest.of(page, size))
                        .map(Mappers::toSummary));
    }

    @Transactional(readOnly = true)
    public AttemptSummary getAttempt(Long id, String userId, boolean admin) {
        Attempt attempt = attempts.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tentative " + id + " introuvable"));
        if (!admin && !attempt.getLearnerId().equals(userId)) {
            throw new ForbiddenException("Cette tentative ne vous appartient pas.");
        }
        return Mappers.toSummary(attempt);
    }

    /** Attribue le plus haut badge dont le seuil est atteint, une seule fois par competence. */
    private BadgeResponse awardBadge(String learnerId, Quiz quiz, Attempt attempt, int score) {
        Optional<Badge> candidate = badges.findFirstByMinScoreLessThanEqualOrderByMinScoreDesc(score);
        if (candidate.isEmpty()) {
            return null;
        }
        Badge badge = candidate.get();
        if (userBadges.existsByLearnerIdAndBadgeIdAndSkillId(learnerId, badge.getId(), quiz.getSkillId())) {
            return null;
        }
        UserBadge userBadge = new UserBadge();
        userBadge.setLearnerId(learnerId);
        userBadge.setBadge(badge);
        userBadge.setSkillId(quiz.getSkillId());
        userBadge.setAttemptId(attempt.getId());
        userBadges.save(userBadge);

        events.publishEvent(LearningEvent.of("badge.awarded", Map.of(
                "learnerId", learnerId,
                "skillId", quiz.getSkillId(),
                "badgeCode", badge.getCode(),
                "badgeName", badge.getName(),
                "score", score)));
        return Mappers.toResponse(badge);
    }
}
