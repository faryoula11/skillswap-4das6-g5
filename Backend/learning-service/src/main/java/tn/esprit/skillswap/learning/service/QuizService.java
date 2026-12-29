package tn.esprit.skillswap.learning.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.skillswap.learning.dto.PageResponse;
import tn.esprit.skillswap.learning.dto.QuestionRequest;
import tn.esprit.skillswap.learning.dto.QuizRequest;
import tn.esprit.skillswap.learning.dto.QuizResponse;
import tn.esprit.skillswap.learning.dto.QuizSummary;
import tn.esprit.skillswap.learning.dto.QuizTakeResponse;
import tn.esprit.skillswap.learning.exception.BusinessRuleException;
import tn.esprit.skillswap.learning.exception.ForbiddenException;
import tn.esprit.skillswap.learning.exception.InvalidDataException;
import tn.esprit.skillswap.learning.exception.ResourceNotFoundException;
import tn.esprit.skillswap.learning.integration.SkillGateway;
import tn.esprit.skillswap.learning.model.AnswerOption;
import tn.esprit.skillswap.learning.model.Question;
import tn.esprit.skillswap.learning.model.Quiz;
import tn.esprit.skillswap.learning.model.QuizStatus;
import tn.esprit.skillswap.learning.repository.AttemptRepository;
import tn.esprit.skillswap.learning.repository.QuestionRepository;
import tn.esprit.skillswap.learning.repository.QuizRepository;

/**
 * Gestion des quiz et de leurs questions (CRUD + publication).
 * Regles : seul le createur (ou un ADMIN) modifie un quiz ; un quiz n'est modifiable qu'en DRAFT ;
 * un quiz n'est passable qu'une fois PUBLISHED.
 */
@Service
public class QuizService {

    private final QuizRepository quizzes;
    private final QuestionRepository questions;
    private final AttemptRepository attempts;
    private final SkillGateway skillGateway;

    public QuizService(QuizRepository quizzes, QuestionRepository questions, AttemptRepository attempts,
                       SkillGateway skillGateway) {
        this.quizzes = quizzes;
        this.questions = questions;
        this.attempts = attempts;
        this.skillGateway = skillGateway;
    }

    // ---------- Quiz ----------

    @Transactional
    public QuizResponse create(QuizRequest request, String userId) {
        checkSkill(request.skillId());
        Quiz quiz = new Quiz();
        quiz.setSkillId(request.skillId());
        quiz.setTitle(request.title().trim());
        quiz.setDescription(request.description());
        quiz.setPassingScore(request.passingScore() == null ? 70 : request.passingScore());
        quiz.setCreatedBy(userId);
        return Mappers.toResponse(quizzes.save(quiz));
    }

    /** Vue complete avec les bonnes reponses : createur ou ADMIN uniquement. */
    @Transactional(readOnly = true)
    public QuizResponse get(Long id, String userId, boolean admin) {
        Quiz quiz = find(id);
        checkOwner(quiz, userId, admin);
        return Mappers.toResponse(quiz);
    }

    /** Vue apprenant : sans les bonnes reponses, quiz publie uniquement. */
    @Transactional(readOnly = true)
    public QuizTakeResponse getForTake(Long id) {
        Quiz quiz = find(id);
        if (quiz.getStatus() != QuizStatus.PUBLISHED) {
            throw new BusinessRuleException("Ce quiz n'est pas publie.");
        }
        return Mappers.toTake(quiz);
    }

    @Transactional(readOnly = true)
    public PageResponse<QuizSummary> search(Long skillId, QuizStatus status, int page, int size) {
        return PageResponse.from(
                quizzes.search(skillId, status, PageRequest.of(page, size, Sort.by("id").descending()))
                        .map(Mappers::toSummary));
    }

    @Transactional
    public QuizResponse update(Long id, QuizRequest request, String userId, boolean admin) {
        Quiz quiz = find(id);
        checkOwner(quiz, userId, admin);
        checkDraft(quiz);
        checkSkill(request.skillId());
        quiz.setSkillId(request.skillId());
        quiz.setTitle(request.title().trim());
        quiz.setDescription(request.description());
        quiz.setPassingScore(request.passingScore() == null ? 70 : request.passingScore());
        return Mappers.toResponse(quiz);
    }

    @Transactional
    public void delete(Long id, String userId, boolean admin) {
        Quiz quiz = find(id);
        checkOwner(quiz, userId, admin);
        if (attempts.existsByQuizId(id)) {
            throw new BusinessRuleException(
                    "Des tentatives existent pour ce quiz : archivez-le au lieu de le supprimer.");
        }
        quizzes.delete(quiz);
    }

    @Transactional
    public QuizResponse publish(Long id, String userId, boolean admin) {
        Quiz quiz = find(id);
        checkOwner(quiz, userId, admin);
        if (quiz.getStatus() != QuizStatus.DRAFT) {
            throw new BusinessRuleException("Seul un quiz en brouillon (DRAFT) peut etre publie.");
        }
        if (quiz.getQuestions().isEmpty()) {
            throw new BusinessRuleException("Ajoutez au moins une question avant de publier le quiz.");
        }
        quiz.setStatus(QuizStatus.PUBLISHED);
        return Mappers.toResponse(quiz);
    }

    @Transactional
    public QuizResponse archive(Long id, String userId, boolean admin) {
        Quiz quiz = find(id);
        checkOwner(quiz, userId, admin);
        if (quiz.getStatus() != QuizStatus.PUBLISHED) {
            throw new BusinessRuleException("Seul un quiz publie (PUBLISHED) peut etre archive.");
        }
        quiz.setStatus(QuizStatus.ARCHIVED);
        return Mappers.toResponse(quiz);
    }

    // ---------- Questions ----------

    @Transactional
    public QuizResponse.QuestionResponse addQuestion(Long quizId, QuestionRequest request, String userId,
                                                     boolean admin) {
        Quiz quiz = find(quizId);
        checkOwner(quiz, userId, admin);
        checkDraft(quiz);
        checkOptions(request);

        Question question = new Question();
        fill(question, request);
        quiz.addQuestion(question);
        return Mappers.toResponse(questions.saveAndFlush(question));
    }

    @Transactional
    public QuizResponse.QuestionResponse updateQuestion(Long questionId, QuestionRequest request, String userId,
                                                        boolean admin) {
        Question question = findQuestion(questionId);
        Quiz quiz = question.getQuiz();
        checkOwner(quiz, userId, admin);
        checkDraft(quiz);
        checkOptions(request);

        question.getOptions().clear();
        fill(question, request);
        return Mappers.toResponse(questions.saveAndFlush(question));
    }

    @Transactional
    public void deleteQuestion(Long questionId, String userId, boolean admin) {
        Question question = findQuestion(questionId);
        Quiz quiz = question.getQuiz();
        checkOwner(quiz, userId, admin);
        checkDraft(quiz);
        quiz.removeQuestion(question);
    }

    // ---------- Aides ----------

    private void fill(Question question, QuestionRequest request) {
        question.setContent(request.content().trim());
        question.setPoints(request.points() == null ? 1 : request.points());
        for (QuestionRequest.OptionRequest option : request.options()) {
            question.addOption(new AnswerOption(option.label().trim(), option.correct()));
        }
    }

    /** Il faut au moins une bonne et une mauvaise reponse, sinon la question n'a pas de sens. */
    private void checkOptions(QuestionRequest request) {
        long correct = request.options().stream().filter(QuestionRequest.OptionRequest::correct).count();
        if (correct == 0) {
            throw new InvalidDataException("options", "Il faut au moins une bonne reponse");
        }
        if (correct == request.options().size()) {
            throw new InvalidDataException("options", "Il faut au moins une mauvaise reponse");
        }
    }

    /** Appel synchrone vers skill-service : on ne cree pas de quiz pour une competence inconnue. */
    private void checkSkill(Long skillId) {
        if (!skillGateway.exists(skillId)) {
            throw new InvalidDataException("skillId", "Competence " + skillId + " introuvable dans le catalogue");
        }
    }

    private Quiz find(Long id) {
        return quizzes.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz " + id + " introuvable"));
    }

    private Question findQuestion(Long id) {
        return questions.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Question " + id + " introuvable"));
    }

    private void checkOwner(Quiz quiz, String userId, boolean admin) {
        if (!admin && !quiz.getCreatedBy().equals(userId)) {
            throw new ForbiddenException("Seul le createur du quiz ou un ADMIN peut effectuer cette action.");
        }
    }

    private void checkDraft(Quiz quiz) {
        if (quiz.getStatus() != QuizStatus.DRAFT) {
            throw new BusinessRuleException("Un quiz publie ou archive n'est plus modifiable.");
        }
    }
}
