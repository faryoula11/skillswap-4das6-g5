package com.skillswap.forumservice.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.skillswap.forumservice.dto.*;
import com.skillswap.forumservice.entity.*;
import com.skillswap.forumservice.exception.ConflictException;
import com.skillswap.forumservice.exception.ForbiddenException;
import com.skillswap.forumservice.exception.NotFoundException;
import com.skillswap.forumservice.exception.UnauthorizedException;
import com.skillswap.forumservice.messaging.ForumEventPublisher;
import com.skillswap.forumservice.messaging.RoutingKeys;
import com.skillswap.forumservice.config.ForumRules;
import com.skillswap.forumservice.monitoring.ForumMetrics;
import com.skillswap.forumservice.repository.*;
import com.skillswap.forumservice.security.AuthenticatedUser;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Logique métier du forum.
 * Règles :
 *  R1  Un sujet porte sur une compétence qui existe (vérifiée auprès de skill-service).
 *  R2  Seul l'auteur modifie son sujet ou sa réponse ; l'auteur ou un ADMIN peut supprimer.
 *  R3  On ne répond pas, et on ne modifie pas, dans un sujet fermé.
 *  R4  Seul l'auteur du sujet choisit la meilleure réponse, une seule par sujet,
 *      et pas sa propre réponse.
 *  R5  Un seul vote (+1 ou -1) par membre et par réponse ; on ne vote pas pour soi.
 *  R6  Un membre ne signale le même contenu qu'une fois ; l'ADMIN traite les signalements.
 *  R7  Une réponse porte le badge "expert" si son auteur offre la compétence du sujet
 *      (liste locale remplie par les messages RabbitMQ de skill-service, voir ExpertService).
 *  R8  Un sujet peut être lié à un échange : il doit exister, le membre doit y participer
 *      et il doit porter sur la même compétence (vérifié auprès de exchange-service).
 */
@Service
@Transactional
public class ForumService {

    private static final int MAX_PAGE_SIZE = 50;
    /** Noms répétés (champ de tri, clés des événements, fin des messages d'erreur). */
    private static final String CREATED_AT = "createdAt";
    private static final String TOPIC_ID = "topicId";
    private static final String SKILL_ID = "skillId";
    private static final String NOT_FOUND = " introuvable.";

    private final TopicRepository topics;
    private final AnswerRepository answers;
    private final VoteRepository votes;
    private final ReportRepository reports;
    private final SkillExpertRepository experts;
    private final SkillVerifier skillVerifier;
    private final ExchangeVerifier exchangeVerifier;
    private final ForumEventPublisher publisher;
    private final ForumMetrics metrics;
    private final ForumRules rules;

    public ForumService(TopicRepository topics, AnswerRepository answers, VoteRepository votes,
                        ReportRepository reports, SkillExpertRepository experts,
                        SkillVerifier skillVerifier, ExchangeVerifier exchangeVerifier,
                        ForumEventPublisher publisher, ForumMetrics metrics,
                        ForumRules rules) {
        this.topics = topics;
        this.answers = answers;
        this.votes = votes;
        this.reports = reports;
        this.experts = experts;
        this.skillVerifier = skillVerifier;
        this.exchangeVerifier = exchangeVerifier;
        this.publisher = publisher;
        this.metrics = metrics;
        this.rules = rules;
    }

    // ------------------------------------------------------------------ sujets

    /**
     * Le fil du forum : filtres combinables (compétence, statut, mot-clé, état, auteur) et tri.
     * Les filtres "mes questions" et "mes réponses" demandent un membre connecté (sinon 401).
     */
    @Transactional(readOnly = true)
    public PageResponse<TopicResponse> searchTopics(Long skillId, TopicStatus status, String q, TopicView view,
                                                    TopicAuthor author, TopicSort sort, AuthenticatedUser user,
                                                    int page, int size) {
        TopicView v = view == null ? TopicView.ALL : view;
        TopicAuthor who = author == null ? TopicAuthor.ANYONE : author;
        if (who != TopicAuthor.ANYONE && user == null) {
            throw new UnauthorizedException("Connecte-toi pour voir tes questions et tes réponses.");
        }
        String pattern = (q == null || q.isBlank()) ? null : "%" + q.trim().toLowerCase() + "%";
        Specification<Topic> statusSpec = (root, query, cb) -> status == null ? null : cb.equal(root.get("status"), status);
        Specification<Topic> spec = Specification.allOf(
                TopicSpecifications.skill(skillId),
                statusSpec,
                TopicSpecifications.keyword(pattern),
                TopicSpecifications.view(v),
                TopicSpecifications.author(who, user == null ? null : user.id()));
        Sort order = sort == TopicSort.ANSWERS
                ? Sort.by(Sort.Order.desc("answerCount"), Sort.Order.desc(CREATED_AT))
                : Sort.by(Sort.Direction.DESC, CREATED_AT);
        Page<Topic> result = topics.findAll(spec, PageRequest.of(page, clamp(size), order));
        return PageResponse.of(result, this::toTopicResponse);
    }

    /** Règles actuelles (Config Server), pour le front. */
    public ForumRulesResponse rules() {
        return new ForumRulesResponse(rules.minAnswerLength());
    }

    /** Chiffres du haut de la page : compteurs, tuiles par compétence, experts actifs. */
    @Transactional(readOnly = true)
    public ForumStatsResponse stats() {
        List<ForumStatsResponse.SkillStat> skills = topics.skillStats(PageRequest.of(0, 4)).stream()
                .map(row -> new ForumStatsResponse.SkillStat((Long) row[0], (String) row[1],
                        number(row[2]), number(row[3])))
                .toList();
        List<ForumStatsResponse.ActiveExpert> active = answers.activeAuthors(PageRequest.of(0, 6)).stream()
                .map(row -> {
                    String userId = (String) row[0];
                    List<String> topSkills = answers.topSkillsOf(userId, PageRequest.of(0, 2)).stream()
                            .map(s -> s[1] != null ? (String) s[1] : "Compétence #" + s[0])
                            .toList();
                    return new ForumStatsResponse.ActiveExpert(userId, (String) row[1],
                            number(row[2]), number(row[3]), topSkills);
                })
                .toList();
        return new ForumStatsResponse(topics.count(), topics.countByAnswerCount(0),
                topics.countByAcceptedAnswerIdIsNotNull(), skills, active);
    }

    @Transactional(readOnly = true)
    public PageResponse<TopicResponse> myTopics(AuthenticatedUser user, int page, int size) {
        Page<Topic> result = topics.findByAuthorId(user.id(),
                PageRequest.of(page, clamp(size), Sort.by(Sort.Direction.DESC, CREATED_AT)));
        return PageResponse.of(result, this::toTopicResponse);
    }

    @Transactional(readOnly = true)
    public TopicResponse getTopic(Long id) {
        return toTopicResponse(findTopic(id));
    }

    public TopicResponse createTopic(TopicRequest request, AuthenticatedUser user) {
        String skillName = skillVerifier.verifyExists(request.skillId());   // R1 (appel synchrone 1 : skill-service)
        exchangeVerifier.verifyParticipant(request.exchangeId(), user.id(), request.skillId());   // R8 (synchrone 2)

        Topic topic = new Topic();
        topic.setTitle(request.title().trim());
        topic.setContent(request.content().trim());
        topic.setSkillId(request.skillId());
        topic.setSkillName(skillName);
        topic.setAuthorName(user.name());
        topic.setExchangeId(request.exchangeId());
        topic.setAuthorId(user.id());
        topic = topics.save(topic);

        publisher.publish(RoutingKeys.TOPIC_CREATED, "ForumTopicCreated", payload(
                TOPIC_ID, topic.getId(),
                SKILL_ID, topic.getSkillId(),
                "exchangeId", topic.getExchangeId(),
                "authorId", topic.getAuthorId(),
                "title", topic.getTitle()));
        metrics.topicCreated();
        return toTopicResponse(topic);
    }

    public TopicResponse updateTopic(Long id, TopicUpdateRequest request, AuthenticatedUser user) {
        Topic topic = findTopic(id);
        requireAuthor(topic.getAuthorId(), user, "modifier ce sujet");   // R2
        requireOpen(topic);                                               // R3
        topic.setTitle(request.title().trim());
        topic.setContent(request.content().trim());
        return toTopicResponse(topic);
    }

    public void deleteTopic(Long id, AuthenticatedUser user) {
        Topic topic = findTopic(id);
        requireAuthorOrAdmin(topic.getAuthorId(), user, "supprimer ce sujet");   // R2
        removeTopic(topic);
    }

    public TopicResponse closeTopic(Long id, AuthenticatedUser user) {
        Topic topic = findTopic(id);
        requireAuthorOrAdmin(topic.getAuthorId(), user, "fermer ce sujet");
        if (topic.isClosed()) {
            throw new ConflictException("Le sujet " + id + " est déjà fermé.");
        }
        topic.close();
        return toTopicResponse(topic);
    }

    // ---------------------------------------------------------------- réponses

    @Transactional(readOnly = true)
    public PageResponse<AnswerResponse> listAnswers(Long topicId, int page, int size) {
        Topic topic = findTopic(topicId);
        Set<String> expertIds = new HashSet<>(experts.findUserIdsBySkillId(topic.getSkillId()));   // R7
        return PageResponse.of(answers.findByTopicOrdered(topicId, PageRequest.of(page, clamp(size))),
                a -> AnswerResponse.from(a, expertIds.contains(a.getAuthorId())));
    }

    public AnswerResponse addAnswer(Long topicId, AnswerRequest request, AuthenticatedUser user) {
        Topic topic = findTopic(topicId);
        requireOpen(topic);                                       // R3
        String content = request.content().trim();
        if (content.length() < rules.minAnswerLength()) {         // règle du Config Server (refresh)
            throw new IllegalArgumentException(
                    "Une réponse doit contenir au moins " + rules.minAnswerLength() + " caractères.");
        }

        Answer answer = new Answer();
        answer.setTopic(topic);
        answer.setAuthorId(user.id());
        answer.setAuthorName(user.name());
        answer.setContent(content);
        answer = answers.save(answer);
        topic.setAnswerCount(topic.getAnswerCount() + 1);

        publisher.publish(RoutingKeys.ANSWER_CREATED, "ForumAnswerCreated", payload(
                "answerId", answer.getId(),
                TOPIC_ID, topic.getId(),
                SKILL_ID, topic.getSkillId(),
                "authorId", answer.getAuthorId(),
                "topicAuthorId", topic.getAuthorId()));
        metrics.answerCreated();
        return toResponse(answer);
    }

    public AnswerResponse updateAnswer(Long answerId, AnswerRequest request, AuthenticatedUser user) {
        Answer answer = findAnswer(answerId);
        requireAuthor(answer.getAuthorId(), user, "modifier cette réponse");   // R2
        requireOpen(answer.getTopic());                                        // R3
        answer.setContent(request.content().trim());
        return toResponse(answer);
    }

    public void deleteAnswer(Long answerId, AuthenticatedUser user) {
        Answer answer = findAnswer(answerId);
        requireAuthorOrAdmin(answer.getAuthorId(), user, "supprimer cette réponse");   // R2
        removeAnswer(answer);
    }

    public AnswerResponse acceptAnswer(Long answerId, AuthenticatedUser user) {
        Answer answer = findAnswer(answerId);
        Topic topic = answer.getTopic();
        if (!topic.getAuthorId().equals(user.id())) {                                  // R4
            throw new ForbiddenException("Seul l'auteur du sujet peut choisir la meilleure réponse.");
        }
        if (answer.getAuthorId().equals(user.id())) {
            throw new ConflictException("Vous ne pouvez pas choisir votre propre réponse.");
        }
        if (topic.getAcceptedAnswerId() != null) {
            throw new ConflictException("Ce sujet a déjà une meilleure réponse.");
        }
        answer.setAccepted(true);
        topic.setAcceptedAnswerId(answer.getId());

        publisher.publish(RoutingKeys.ANSWER_ACCEPTED, "ForumAnswerAccepted", payload(
                "answerId", answer.getId(),
                TOPIC_ID, topic.getId(),
                SKILL_ID, topic.getSkillId(),
                "answerAuthorId", answer.getAuthorId(),
                "topicAuthorId", topic.getAuthorId()));
        metrics.answerAccepted();
        return toResponse(answer);
    }

    // ------------------------------------------------------------------- votes

    public AnswerResponse vote(Long answerId, int value, AuthenticatedUser user) {
        if (value != 1 && value != -1) {
            throw new IllegalArgumentException("Le vote doit valoir 1 ou -1.");
        }
        Answer answer = findAnswer(answerId);
        if (answer.getAuthorId().equals(user.id())) {                                  // R5
            throw new ConflictException("Vous ne pouvez pas voter pour votre propre réponse.");
        }
        Vote vote = votes.findByAnswerIdAndVoterId(answerId, user.id()).orElseGet(() -> {
            Vote v = new Vote();
            v.setAnswer(answer);
            v.setVoterId(user.id());
            return v;
        });
        vote.setValue(value);
        votes.saveAndFlush(vote);
        answer.setScore(votes.sumByAnswerId(answerId));
        return toResponse(answer);
    }

    public AnswerResponse removeVote(Long answerId, AuthenticatedUser user) {
        Answer answer = findAnswer(answerId);
        Vote vote = votes.findByAnswerIdAndVoterId(answerId, user.id())
                .orElseThrow(() -> new NotFoundException("Vous n'avez pas voté pour la réponse " + answerId + "."));
        votes.delete(vote);
        votes.flush();
        answer.setScore(votes.sumByAnswerId(answerId));
        return toResponse(answer);
    }

    // ----------------------------------------------------------- signalements

    public ReportResponse report(ReportRequest request, AuthenticatedUser user) {
        if (request.targetType() == ReportTarget.TOPIC) {
            findTopic(request.targetId());
        } else {
            findAnswer(request.targetId());
        }
        if (reports.existsByTargetTypeAndTargetIdAndReporterId(request.targetType(), request.targetId(), user.id())) {
            throw new ConflictException("Vous avez déjà signalé ce contenu.");                // R6
        }
        Report report = new Report();
        report.setTargetType(request.targetType());
        report.setTargetId(request.targetId());
        report.setReporterId(user.id());
        report.setReason(request.reason().trim());
        metrics.reportCreated();
        return toReportResponse(reports.save(report));
    }

    @Transactional(readOnly = true)
    public PageResponse<ReportResponse> listReports(ReportStatus status, int page, int size, AuthenticatedUser user) {
        requireAdmin(user);
        PageRequest pageable = PageRequest.of(page, clamp(size), Sort.by(Sort.Direction.ASC, CREATED_AT));
        Page<Report> result = status == null ? reports.findAll(pageable) : reports.findByStatus(status, pageable);
        return PageResponse.of(result, this::toReportResponse);
    }

    public ReportResponse decideReport(Long reportId, ReportDecisionRequest decision, AuthenticatedUser user) {
        requireAdmin(user);
        Report report = reports.findById(reportId)
                .orElseThrow(() -> new NotFoundException("Signalement " + reportId + NOT_FOUND));
        if (report.getStatus() != ReportStatus.PENDING) {
            throw new ConflictException("Ce signalement a déjà été traité.");
        }
        report.setStatus(Boolean.TRUE.equals(decision.accepted()) ? ReportStatus.RESOLVED : ReportStatus.REJECTED);
        report.setResolvedAt(LocalDateTime.now(ZoneId.systemDefault()));
        if (Boolean.TRUE.equals(decision.accepted()) && decision.removeContent()) {
            if (report.getTargetType() == ReportTarget.TOPIC) {
                topics.findById(report.getTargetId()).ifPresent(this::removeTopic);
            } else {
                answers.findById(report.getTargetId()).ifPresent(this::removeAnswer);
            }
        }
        return toReportResponse(report);
    }

    /** Ajoute au signalement le sujet à ouvrir (pour une réponse : le sujet qui la contient). */
    private ReportResponse toReportResponse(Report report) {
        Long topicId = report.getTargetType() == ReportTarget.TOPIC
                ? topics.findById(report.getTargetId()).map(Topic::getId).orElse(null)
                : answers.findById(report.getTargetId()).map(a -> a.getTopic().getId()).orElse(null);
        return ReportResponse.from(report, topicId);
    }

    // ---------------------------------------------------------------- outils

    /** Supprime un sujet, ses réponses (cascade) et les votes sur ces réponses. */
    private void removeTopic(Topic topic) {
        votes.deleteByTopicId(topic.getId());
        topics.delete(topic);
    }

    /** Supprime une réponse et ses votes, et met à jour le sujet. */
    private void removeAnswer(Answer answer) {
        votes.deleteByAnswerId(answer.getId());
        Topic topic = answer.getTopic();
        if (answer.getId().equals(topic.getAcceptedAnswerId())) {
            topic.setAcceptedAnswerId(null);
        }
        topic.setAnswerCount(Math.max(0, topic.getAnswerCount() - 1));
        topic.getAnswers().remove(answer);
        answers.delete(answer);
    }

    /** Sujet + aperçu de sa meilleure réponse (affichée directement dans le fil). */
    private TopicResponse toTopicResponse(Topic topic) {
        AnswerResponse best = topic.getAcceptedAnswerId() == null ? null
                : answers.findById(topic.getAcceptedAnswerId()).map(this::toResponse).orElse(null);
        return TopicResponse.from(topic, best);
    }

    private static long number(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    private AnswerResponse toResponse(Answer answer) {
        boolean expert = experts.existsByUserIdAndSkillId(answer.getAuthorId(), answer.getTopic().getSkillId());
        return AnswerResponse.from(answer, expert);
    }

    private Topic findTopic(Long id) {
        return topics.findById(id).orElseThrow(() -> new NotFoundException("Sujet " + id + NOT_FOUND));
    }

    private Answer findAnswer(Long id) {
        return answers.findById(id).orElseThrow(() -> new NotFoundException("Réponse " + id + NOT_FOUND));
    }

    private static void requireOpen(Topic topic) {
        if (topic.isClosed()) {
            throw new ConflictException("Le sujet " + topic.getId() + " est fermé.");
        }
    }

    private static void requireAuthor(String authorId, AuthenticatedUser user, String action) {
        if (!authorId.equals(user.id())) {
            throw new ForbiddenException("Seul l'auteur peut " + action + ".");
        }
    }

    private static void requireAuthorOrAdmin(String authorId, AuthenticatedUser user, String action) {
        if (!authorId.equals(user.id()) && !user.isAdmin()) {
            throw new ForbiddenException("Seul l'auteur ou un administrateur peut " + action + ".");
        }
    }

    private static void requireAdmin(AuthenticatedUser user) {
        if (!user.isAdmin()) {
            throw new ForbiddenException("Action réservée aux administrateurs.");
        }
    }

    private static int clamp(int size) {
        return Math.max(1, Math.min(size, MAX_PAGE_SIZE));
    }

    private static Map<String, Object> payload(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

}
