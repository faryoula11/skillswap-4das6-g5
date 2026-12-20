package tn.esprit.exchangeservice.Services;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.web.server.ResponseStatusException;
import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.Entities.TrainingSession;
import tn.esprit.exchangeservice.Repositories.ExchangeRepository;
import tn.esprit.exchangeservice.Repositories.TrainingSessionRepository;
import tn.esprit.exchangeservice.dto.ExchangeStatisticsResponse;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import tn.esprit.exchangeservice.Entities.SessionStatus;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;


import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;

import java.util.List;
import java.util.NoSuchElementException;
import tn.esprit.exchangeservice.client.CreditClient;
import tn.esprit.exchangeservice.client.SkillClient;
import tn.esprit.exchangeservice.Exceptions.CreditServiceUnavailableException;
import tn.esprit.exchangeservice.Exceptions.InsufficientCreditsException;
import tn.esprit.exchangeservice.Exceptions.SkillServiceUnavailableException;

import tn.esprit.exchangeservice.messaging.ExchangeEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import feign.FeignException;
import tn.esprit.exchangeservice.dto.SkillDetailsResponse;
import tn.esprit.exchangeservice.dto.SkillOfferPage;
import tn.esprit.exchangeservice.messaging.ExchangeCompletedEvent;


@Service
public class ExchangeService {

    private static final String DUPLICATE_EXCHANGE =
            "Un échange en attente ou accepté existe déjà "
                    + "avec ce formateur pour cette compétence";
    private static final String ACTIVE_EXCHANGE_INDEX = "uk_exchange_actif";
    private static final String UNIQUE_VIOLATION = "23505";

    private final ExchangeRepository exchangeRepository;
    private final TrainingSessionRepository sessionRepository;
    private final SkillClient skillClient;
    private final ExchangeEventPublisher eventPublisher;
    private final CreditClient creditClient;
    private final BigDecimal creditAmount;

    public ExchangeService(
            ExchangeRepository exchangeRepository,
            TrainingSessionRepository sessionRepository,
            SkillClient skillClient,
            ExchangeEventPublisher eventPublisher,
            CreditClient creditClient,
            @Value("${exchange.credit-amount:1.00}") BigDecimal creditAmount) {

        this.exchangeRepository = exchangeRepository;
        this.sessionRepository = sessionRepository;
        this.skillClient = skillClient;
        this.eventPublisher = eventPublisher;
        this.creditClient = creditClient;
        this.creditAmount = creditAmount;
    }
    private void publishAfterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        action.run();
                    }
                }
        );
    }

    @Transactional
    public Exchange createExchange(
            Long requesterId,
            Long receiverId,
            Long skillId) {

        if (requesterId == null ||
                receiverId == null ||
                skillId == null) {
            throw new IllegalArgumentException(
                    "Les identifiants sont obligatoires"
            );
        }

        if (requesterId.equals(receiverId)) {
            throw new IllegalArgumentException(
                    "Un utilisateur ne peut pas échanger avec lui-même"
            );
        }

        Exchange exchange = new Exchange();
        exchange.setRequesterId(requesterId);
        exchange.setReceiverId(receiverId);
        exchange.setSkillId(skillId);

        return exchangeRepository.save(exchange);
    }

    @Transactional(readOnly = true)
    public Exchange getExchangeById(Long id) {
        return exchangeRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException(
                        "Échange introuvable : " + id
                ));
    }

    private void cancelWithSessions(Exchange exchange) {

        exchange.cancel();

        // Refuse l'annulation si une séance a déjà commencé
        sessionRepository.findByExchangeId(exchange.getId())
                .forEach(TrainingSession::cancel);
    }

    // Verrouille la ligne : accepter, refuser et annuler ne peuvent pas se chevaucher
    private Exchange getExchangeForUpdate(Long id) {
        return exchangeRepository.findWithLockById(id)
                .orElseThrow(() -> new NoSuchElementException(
                        "Échange introuvable : " + id
                ));
    }

    @Transactional(readOnly = true)
    public List<Exchange> getUserExchanges(Long userId) {
        return exchangeRepository
                .findByRequesterIdOrReceiverId(userId, userId);
    }

    @Transactional
    public Exchange acceptExchange(Long id, Long userId) {
        Exchange exchange = getExchangeById(id);

        if (!exchange.getReceiverId().equals(userId)) {
            throw new SecurityException(
                    "Seul le destinataire peut accepter"
            );
        }

        exchange.accept();
        return exchangeRepository.save(exchange);
    }

    @Transactional
    public Exchange rejectExchange(Long id, Long userId) {
        Exchange exchange = getExchangeById(id);

        if (!exchange.getReceiverId().equals(userId)) {
            throw new SecurityException(
                    "Seul le destinataire peut refuser"
            );
        }

        exchange.reject();
        return exchangeRepository.save(exchange);
    }

    @Transactional
    public Exchange cancelExchange(Long id, Long userId) {
        Exchange exchange = getExchangeById(id);

        if (!exchange.getRequesterId().equals(userId)) {
            throw new SecurityException(
                    "Seul le demandeur peut annuler"
            );
        }

        cancelWithSessions(exchange);

        Exchange saved = exchangeRepository.save(exchange);

        publishAfterCommit(
                () -> eventPublisher.publishCancelled(saved.getId())
        );

        return saved;
    }

    @Transactional
    public Exchange completeExchange(Long id, Long userId) {
        Exchange exchange = getExchangeForUpdate(id);

        if (!exchange.getRequesterId().equals(userId)) {
            throw new SecurityException(
                    "Seul le demandeur peut confirmer la fin"
            );
        }

        if (exchange.getStatus() == ExchangeStatus.COMPLETED) {
            return exchange;
        }

        requireConfirmedSession(exchange);
        exchange.complete();

        Exchange saved = exchangeRepository.save(exchange);

        publishAfterCommit(
                () -> eventPublisher.publishCompleted(saved.getId())
        );

        return saved;
    }


    @Transactional(readOnly = true)
    public List<Exchange> getMySecureExchanges(String keycloakId) {

        if (keycloakId == null || keycloakId.isBlank()) {
            throw new IllegalArgumentException(
                    "Identifiant Keycloak obligatoire"
            );
        }

        return exchangeRepository
                .findByRequesterKeycloakIdOrReceiverKeycloakId(
                        keycloakId,
                        keycloakId
                );
    }



    @Transactional
    public Exchange createSecureExchange(
            String requesterKeycloakId,
            String receiverKeycloakId,
            Long skillId,
            String authorization) {

        if (requesterKeycloakId == null ||
                requesterKeycloakId.isBlank() ||
                receiverKeycloakId == null ||
                receiverKeycloakId.isBlank() ||
                skillId == null) {

            throw new IllegalArgumentException(
                    "Les identifiants des participants et la compétence sont obligatoires"
            );
        }

        if (requesterKeycloakId.equals(receiverKeycloakId)) {
            throw new IllegalArgumentException(
                    "Un utilisateur ne peut pas créer un échange avec lui-même"
            );
        }

        requireActiveOffer(receiverKeycloakId, skillId, authorization);

        // Refuse le cas courant ; l'index uk_exchange_actif (sql/V001) couvre
        // les créations simultanées.
        if (exchangeRepository
                .existsByRequesterKeycloakIdAndReceiverKeycloakIdAndSkillIdAndStatusIn(
                        requesterKeycloakId,
                        receiverKeycloakId,
                        skillId,
                        List.of(ExchangeStatus.PENDING, ExchangeStatus.ACCEPTED)
                )) {

            throw new IllegalStateException(DUPLICATE_EXCHANGE);
        }

        Exchange exchange = new Exchange();

        exchange.setSkillId(skillId);

        exchange.assignKeycloakParticipants(
                requesterKeycloakId,
                receiverKeycloakId
        );

        try {
            // Identifiant généré par la base : l'INSERT part dès save()
            return exchangeRepository.save(exchange);

        } catch (DataIntegrityViolationException e) {

            if (violatesActiveExchangeIndex(e)) {
                throw new IllegalStateException(DUPLICATE_EXCHANGE, e);
            }
            throw e;
        }
    }



    // Hibernate ne retrouve le nom de la contrainte que dans un message anglais :
    // on lit donc le code SQL et le nom de l'index, présents dans toutes les langues.
    private boolean violatesActiveExchangeIndex(Throwable error) {

        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql
                    && UNIQUE_VIOLATION.equals(sql.getSQLState())
                    && sql.getMessage() != null
                    && sql.getMessage().contains(ACTIVE_EXCHANGE_INDEX)) {
                return true;
            }
        }
        return false;
    }

    private void requireActiveOffer(
            String teacherId,
            Long skillId,
            String authorization) {

        boolean offered;

        try {
            SkillOfferPage offers =
                    skillClient.findOffers(authorization, teacherId, skillId);

            offered = offers != null
                    && offers.hasActiveOffer(teacherId, skillId);

        } catch (feign.RetryableException e) {
            throw new SkillServiceUnavailableException(
                    "Skill Service est temporairement indisponible",
                    e
            );

        } catch (FeignException e) {
            throw new SkillServiceUnavailableException(
                    "Impossible de vérifier la compétence auprès de Skill Service",
                    e
            );
        }

        if (!offered) {
            throw new IllegalArgumentException(
                    "Ce formateur ne propose pas cette compétence actuellement"
            );
        }
    }

    @Transactional
    public Exchange acceptSecureExchange(
            Long exchangeId,
            String connectedUserId,
            String authorization) {

        Exchange exchange = getExchangeForUpdate(exchangeId);

        if (exchange.getReceiverKeycloakId() == null) {
            throw new IllegalStateException(
                    "Cet échange utilise l'ancien système d'identification"
            );
        }

        if (!exchange.getReceiverKeycloakId()
                .equals(connectedUserId)) {

            throw new SecurityException(
                    "Seul le formateur peut accepter cet échange"
            );
        }

        // Vérifie le statut avant l'appel distant ; annulé si la réservation échoue
        exchange.accept();

        reserveCredits(exchange, authorization);

        return exchangeRepository.save(exchange);
    }

    private void reserveCredits(Exchange exchange, String authorization) {

        try {
            // Crée le portefeuille du formateur connecté s'il n'existe pas encore
            creditClient.ensureMyWallet(authorization);

            // eventId stable : un nouvel essai ne débite pas deux fois
            creditClient.reserveCredits(
                    authorization,
                    new CreditClient.HoldRequest(
                            exchange.getId(),
                            exchange.getRequesterKeycloakId(),
                            exchange.getReceiverKeycloakId(),
                            creditAmount,
                            "exchange-accepted-" + exchange.getId()
                    )
            );

        } catch (FeignException e) {

            switch (e.status()) {
                case 402 -> throw new InsufficientCreditsException(
                        "L'apprenant n'a pas assez de crédits pour cet échange"
                );
                case 404 -> throw new IllegalStateException(
                        "L'apprenant n'a pas encore de portefeuille de crédits"
                );
                case 409 -> throw new IllegalStateException(
                        "Crédits non réservables : portefeuille inactif ou réservation déjà existante"
                );
                default -> throw new CreditServiceUnavailableException(
                        "Impossible de réserver les crédits auprès de Credit Service",
                        e
                );
            }
        }
    }


    @Transactional
    public Exchange rejectSecureExchange(
            Long exchangeId,
            String connectedUserId) {

        Exchange exchange = getExchangeForUpdate(exchangeId);

        if (exchange.getReceiverKeycloakId() == null) {
            throw new IllegalStateException(
                    "Cet échange utilise l'ancien système d'identification"
            );
        }

        if (!exchange.getReceiverKeycloakId().equals(connectedUserId)) {
            throw new SecurityException(
                    "Seul le formateur peut refuser cet échange"
            );
        }

        exchange.reject();

        Exchange saved = exchangeRepository.save(exchange);

        // Rembourse une éventuelle réservation laissée par une acceptation
        // interrompue (timeout) ; sans effet s'il n'y en a pas
        publishAfterCommit(
                () -> eventPublisher.publishCancelled(saved.getId())
        );

        return saved;
    }


    @Transactional
    public Exchange cancelSecureExchange(
            Long exchangeId,
            String connectedUserId) {

        Exchange exchange = getExchangeForUpdate(exchangeId);

        if (exchange.getRequesterKeycloakId() == null) {
            throw new IllegalStateException(
                    "Cet échange utilise l'ancien système d'identification"
            );
        }

        boolean isRequester =
                exchange.getRequesterKeycloakId().equals(connectedUserId);

        // Une demande en attente se refuse ; une fois acceptée,
        // chaque participant peut l'annuler avant le début de la séance
        boolean isReceiverOfAccepted =
                exchange.getStatus() == ExchangeStatus.ACCEPTED
                        && connectedUserId != null
                        && connectedUserId.equals(
                                exchange.getReceiverKeycloakId());

        if (!isRequester && !isReceiverOfAccepted) {
            throw new SecurityException(
                    "Vous n'êtes pas autorisé à annuler cet échange"
            );
        }

        cancelWithSessions(exchange);

        Exchange saved = exchangeRepository.save(exchange);

        publishAfterCommit(
                () -> eventPublisher.publishCancelled(saved.getId())
        );

        return saved;
    }


    @Transactional(readOnly = true)
    public Exchange getSecureExchangeById(
            Long exchangeId,
            String connectedUserId) {

        Exchange exchange = getExchangeById(exchangeId);

        if (exchange.getRequesterKeycloakId() == null ||
                exchange.getReceiverKeycloakId() == null) {
            throw new IllegalStateException(
                    "Cet échange utilise l'ancien système d'identification"
            );
        }

        boolean isRequester = connectedUserId.equals(
                exchange.getRequesterKeycloakId()
        );

        boolean isReceiver = connectedUserId.equals(
                exchange.getReceiverKeycloakId()
        );

        if (!isRequester && !isReceiver) {
            throw new SecurityException(
                    "Vous n'êtes pas autorisé à consulter cet échange"
            );
        }

        return exchange;
    }

    @Transactional(readOnly = true)
    public ExchangeStatisticsResponse getMyStatistics(
            String connectedUserId) {

        if (connectedUserId == null || connectedUserId.isBlank()) {
            throw new SecurityException(
                    "Utilisateur Keycloak non authentifié"
            );
        }

        List<Exchange> exchanges =
                exchangeRepository.findByRequesterKeycloakIdOrReceiverKeycloakId(
                        connectedUserId,
                        connectedUserId
                );

        long total = exchanges.size();

        long pending = exchanges.stream()
                .filter(e -> e.getStatus() == ExchangeStatus.PENDING)
                .count();

        long accepted = exchanges.stream()
                .filter(e -> e.getStatus() == ExchangeStatus.ACCEPTED)
                .count();

        long rejected = exchanges.stream()
                .filter(e -> e.getStatus() == ExchangeStatus.REJECTED)
                .count();

        long cancelled = exchanges.stream()
                .filter(e -> e.getStatus() == ExchangeStatus.CANCELLED)
                .count();

        long completed = exchanges.stream()
                .filter(e -> e.getStatus() == ExchangeStatus.COMPLETED)
                .count();

        double completionRate = total == 0
                ? 0.0
                : Math.round((completed * 10000.0) / total) / 100.0;

        return new ExchangeStatisticsResponse(
                total,
                pending,
                accepted,
                rejected,
                cancelled,
                completed,
                completionRate
        );
    }



    @Transactional(readOnly = true)
    public Page<Exchange> getMyExchangeHistory(
            String connectedUserId,
            ExchangeStatus status,
            LocalDate startDate,
            LocalDate endDate,
            int page,
            int size) {

        if (connectedUserId == null || connectedUserId.isBlank()) {
            throw new SecurityException(
                    "Utilisateur Keycloak non authentifié"
            );
        }

        if (page < 0) {
            throw new IllegalArgumentException(
                    "Le numéro de page ne peut pas être négatif"
            );
        }

        if (size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "La taille de page doit être entre 1 et 100"
            );
        }

        if (startDate != null && endDate != null
                && startDate.isAfter(endDate)) {
            throw new IllegalArgumentException(
                    "La date de début doit précéder la date de fin"
            );
        }

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt")
                        .and(Sort.by(Sort.Direction.DESC, "id"))
        );

        Specification<Exchange> specification =
                (root, query, cb) -> {

                    List<Predicate> conditions = new ArrayList<>();

                    conditions.add(
                            cb.or(
                                    cb.equal(
                                            root.get("requesterKeycloakId"),
                                            connectedUserId
                                    ),
                                    cb.equal(
                                            root.get("receiverKeycloakId"),
                                            connectedUserId
                                    )
                            )
                    );

                    if (status != null) {
                        conditions.add(
                                cb.equal(root.get("status"), status)
                        );
                    }

                    if (startDate != null) {
                        conditions.add(
                                cb.greaterThanOrEqualTo(
                                        root.get("createdAt"),
                                        startDate.atStartOfDay()
                                )
                        );
                    }

                    if (endDate != null) {
                        if (endDate.equals(LocalDate.MAX)) {
                            throw new IllegalArgumentException(
                                    "Date de fin trop grande"
                            );
                        }

                        conditions.add(
                                cb.lessThan(
                                        root.get("createdAt"),
                                        endDate.plusDays(1).atStartOfDay()
                                )
                        );
                    }

                    return cb.and(conditions.toArray(new Predicate[0]));
                };

        return exchangeRepository.findAll(
                specification,
                pageable
        );
    }


    @Transactional
    public Exchange completeSecureExchange(Long id, String keycloakId) {

        Exchange exchange = getExchangeForUpdate(id);

        if (keycloakId == null ||
                !keycloakId.equals(exchange.getRequesterKeycloakId())) {

            throw new SecurityException(
                    "Seul le demandeur peut confirmer la fin"
            );
        }

        return completeAndPublish(exchange);
    }

    // Seule la double confirmation de la séance autorise la fin de l'échange
    private void requireConfirmedSession(Exchange exchange) {

        if (exchange.getStatus() != ExchangeStatus.ACCEPTED) {
            // Exchange.complete() refuse déjà les autres statuts
            return;
        }

        boolean confirmed = sessionRepository
                .findByExchangeId(exchange.getId())
                .stream()
                .anyMatch(session ->
                        session.getStatus() == SessionStatus.COMPLETED
                                && session.isRequesterConfirmed()
                                && session.isReceiverConfirmed()
                );

        if (!confirmed) {
            throw new IllegalStateException(
                    "Les deux participants doivent confirmer la séance "
                            + "avant la fin de l'échange"
            );
        }
    }

    // Termine l'échange et publie exchange.completed (transfert des crédits).
    // Sans effet si l'échange est déjà terminé : l'événement n'est pas republié.
    // L'appelant doit avoir verrouillé l'échange.
    @Transactional
    public Exchange completeAndPublish(Exchange exchange) {

        if (exchange.getStatus() == ExchangeStatus.COMPLETED) {
            return exchange;
        }

        requireConfirmedSession(exchange);
        exchange.complete();

        Exchange saved = exchangeRepository.save(exchange);

        Long exchangeId = saved.getId();
        Long skillId = saved.getSkillId();

        String learnerId = saved.getRequesterKeycloakId();
        String teacherId = saved.getReceiverKeycloakId();

        Instant occurredAt = Instant.now();

        publishAfterCommit(() -> {

            String skillName = resolveSkillName(skillId);

            ExchangeCompletedEvent event = new ExchangeCompletedEvent(
                    "exchange-completed-" + exchangeId,
                    exchangeId,
                    learnerId,
                    teacherId,
                    learnerId,
                    teacherId,
                    skillId,
                    skillName,
                    occurredAt
            );

            eventPublisher.publishCompleted(event);
        });

        return saved;
    }

    private String resolveSkillName(Long skillId) {

        try {
            SkillDetailsResponse skill =
                    skillClient.getSkillById(skillId);

            return skill != null ? skill.name() : null;

        } catch (FeignException ex) {

            System.err.println(
                    "Impossible de récupérer le nom de la compétence "
                            + skillId
            );

            return null;
        }
    }
}