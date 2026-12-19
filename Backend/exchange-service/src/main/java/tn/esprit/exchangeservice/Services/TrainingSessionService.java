
package tn.esprit.exchangeservice.Services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import tn.esprit.exchangeservice.Entities.SessionStatus;
import tn.esprit.exchangeservice.Entities.TrainingSession;
import tn.esprit.exchangeservice.Repositories.ExchangeRepository;
import tn.esprit.exchangeservice.Repositories.TrainingSessionRepository;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class TrainingSessionService {

    private final TrainingSessionRepository sessionRepository;
    private final ExchangeRepository exchangeRepository;
    private final ExchangeService exchangeService;

    public TrainingSessionService(
            TrainingSessionRepository sessionRepository,
            ExchangeRepository exchangeRepository,
            ExchangeService exchangeService) {

        this.sessionRepository = sessionRepository;
        this.exchangeRepository = exchangeRepository;
        this.exchangeService = exchangeService;
    }

    @Transactional
    public TrainingSession scheduleSession(
            Long exchangeId,
            LocalDateTime scheduledAt,
            Integer durationMinutes) {

        if (exchangeId == null
                || scheduledAt == null
                || durationMinutes == null) {

            throw new IllegalArgumentException(
                    "Tous les champs sont obligatoires"
            );
        }

        Exchange exchange = exchangeRepository
                .findById(exchangeId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Échange introuvable : " + exchangeId
                ));

        if (exchange.getStatus() != ExchangeStatus.ACCEPTED) {
            throw new IllegalStateException(
                    "La formation nécessite un échange accepté"
            );
        }

        if (!scheduledAt.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException(
                    "La date doit être dans le futur"
            );
        }

        if (durationMinutes <= 0) {
            throw new IllegalArgumentException(
                    "La durée doit être supérieure à zéro"
            );
        }

        if (sessionRepository.existsByExchangeId(exchangeId)) {
            throw new IllegalStateException(
                    "Une séance existe déjà pour cet échange"
            );
        }

        checkSchedulingConflict(
                exchangeId,
                scheduledAt,
                durationMinutes,
                null
        );

        TrainingSession session = new TrainingSession(
                exchangeId,
                scheduledAt,
                durationMinutes,
                null
        );

        return sessionRepository.save(session);
    }


    @Transactional(readOnly = true)
    public TrainingSession getSessionById(Long id) {

        return sessionRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException(
                        "Séance introuvable : " + id
                ));
    }

    @Transactional(readOnly = true)
    public List<TrainingSession> getSessionsByExchangeId(
            Long exchangeId) {

        return sessionRepository.findByExchangeId(exchangeId);
    }


    @Transactional
    public TrainingSession generateMeetingLink(Long sessionId) {

        TrainingSession session = getSessionById(sessionId);

        if (session.getStatus() != SessionStatus.SCHEDULED) {
            throw new IllegalStateException(
                    "La séance doit être programmée"
            );
        }

        String meetingLink =
                "https://meet.jit.si/SkillSwap-"
                        + UUID.randomUUID();

        session.assignMeetingLink(meetingLink);

        return sessionRepository.save(session);
    }

    @Transactional
    public TrainingSession startSession(Long sessionId) {

        TrainingSession session = getSessionById(sessionId);

        session.startSession();

        return sessionRepository.save(session);
    }

    @Transactional
    public TrainingSession rescheduleSession(
            Long sessionId,
            LocalDateTime newScheduledAt,
            Integer newDurationMinutes) {

        TrainingSession session = getSessionById(sessionId);

        if (newScheduledAt == null
                || newDurationMinutes == null) {

            throw new IllegalArgumentException(
                    "La date et la durée sont obligatoires"
            );
        }

        if (!newScheduledAt.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException(
                    "La nouvelle date doit être dans le futur"
            );
        }

        if (newDurationMinutes <= 0) {
            throw new IllegalArgumentException(
                    "La durée doit être supérieure à zéro"
            );
        }

        checkSchedulingConflict(
                session.getExchangeId(),
                newScheduledAt,
                newDurationMinutes,
                sessionId
        );

        session.reschedule(
                newScheduledAt,
                newDurationMinutes
        );

        return sessionRepository.save(session);
    }

    @Transactional
    public TrainingSession finishSession(Long sessionId) {

        TrainingSession session = getSessionById(sessionId);

        session.finishSession();

        return sessionRepository.save(session);
    }

    @Transactional
    public TrainingSession confirmSession(
            Long sessionId,
            Long userId) {

        TrainingSession session = getSessionById(sessionId);

        Exchange exchange = exchangeRepository
                .findById(session.getExchangeId())
                .orElseThrow(() -> new NoSuchElementException(
                        "Échange associé introuvable"
                ));

        if (exchange.getRequesterKeycloakId() != null
                || exchange.getReceiverKeycloakId() != null) {

            throw new IllegalStateException(
                    "La confirmation de cet échange doit "
                            + "utiliser les identités Keycloak"
            );
        }

        if (exchange.getRequesterId() == null
                || exchange.getReceiverId() == null) {

            throw new IllegalStateException(
                    "Identifiants des participants manquants"
            );
        }

        session.confirmParticipation(
                userId,
                exchange.getRequesterId(),
                exchange.getReceiverId()
        );

        if (session.getStatus() == SessionStatus.COMPLETED) {
            exchange.complete();
            exchangeRepository.save(exchange);
        }

        return sessionRepository.save(session);
    }


    private void checkSchedulingConflict(
            Long exchangeId,
            LocalDateTime scheduledAt,
            Integer durationMinutes,
            Long excludedSessionId) {

        Exchange currentExchange = exchangeRepository
                .findById(exchangeId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Échange introuvable : " + exchangeId
                ));

        LocalDateTime newEnd =
                scheduledAt.plusMinutes(durationMinutes);

        List<TrainingSession> existingSessions =
                sessionRepository.findByStatusIn(
                        Arrays.asList(
                                SessionStatus.SCHEDULED,
                                SessionStatus.IN_PROGRESS
                        )
                );

        for (TrainingSession existing : existingSessions) {

            if (excludedSessionId != null
                    && excludedSessionId.equals(existing.getId())) {
                continue;
            }

            Exchange otherExchange = exchangeRepository
                    .findById(existing.getExchangeId())
                    .orElse(null);

            if (otherExchange == null) {
                continue;
            }

            String requester =
                    currentExchange.getRequesterKeycloakId();

            String receiver =
                    currentExchange.getReceiverKeycloakId();

            // Identifiants Keycloak de l'autre échange
            String otherRequester =
                    otherExchange.getRequesterKeycloakId();

            String otherReceiver =
                    otherExchange.getReceiverKeycloakId();

            // Vérifier si les échanges partagent un participant
            boolean sameParticipant =
                    (requester != null && (
                            requester.equals(otherRequester)
                                    || requester.equals(otherReceiver)
                    ))
                            || (receiver != null && (
                            receiver.equals(otherRequester)
                                    || receiver.equals(otherReceiver)
                    ));

            if (!sameParticipant) {
                continue;
            }

            LocalDateTime existingStart =
                    existing.getScheduledAt();

            LocalDateTime existingEnd =
                    existingStart.plusMinutes(
                            existing.getDurationMinutes()
                    );

            boolean overlap =
                    scheduledAt.isBefore(existingEnd)
                            && existingStart.isBefore(newEnd);

            if (overlap) {
                throw new IllegalStateException(
                        "Conflit horaire : un participant possède "
                                + "déjà une formation sur ce créneau"
                );
            }
        }
    }

    private Exchange requireParticipant(
            Long exchangeId,
            String connectedUserId) {

        Exchange exchange = exchangeRepository
                .findById(exchangeId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Échange introuvable : " + exchangeId
                ));

        String requester =
                exchange.getRequesterKeycloakId();

        String receiver =
                exchange.getReceiverKeycloakId();

        if (connectedUserId == null
                || connectedUserId.isBlank()
                || requester == null
                || receiver == null) {

            throw new SecurityException(
                    "Accès refusé : identité Keycloak manquante"
            );
        }

        boolean isRequester =
                connectedUserId.equals(requester);

        boolean isReceiver =
                connectedUserId.equals(receiver);

        if (!isRequester && !isReceiver) {
            throw new SecurityException(
                    "Vous ne participez pas à cet échange"
            );
        }

        return exchange;
    }

    private void lockExchange(Long exchangeId) {
        exchangeRepository.findWithLockById(exchangeId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Échange introuvable : " + exchangeId
                ));
    }

    // Verrouille l'échange avant de lire la séance, pour ne pas
    // modifier une séance en cours d'annulation
    private TrainingSession getSessionForUpdate(
            Long sessionId,
            String connectedUserId) {

        Long exchangeId = sessionRepository
                .findExchangeIdBySessionId(sessionId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Séance introuvable : " + sessionId
                ));

        lockExchange(exchangeId);

        return getSessionByIdSecure(sessionId, connectedUserId);
    }

    @Transactional
    public TrainingSession scheduleSessionSecure(
            Long exchangeId,
            LocalDateTime scheduledAt,
            Integer durationMinutes,
            String connectedUserId) {

        lockExchange(exchangeId);
        requireParticipant(exchangeId, connectedUserId);

        return scheduleSession(
                exchangeId, scheduledAt, durationMinutes
        );
    }

    @Transactional(readOnly = true)
    public TrainingSession getSessionByIdSecure(
            Long sessionId,
            String connectedUserId) {

        TrainingSession session = getSessionById(sessionId);

        requireParticipant(
                session.getExchangeId(), connectedUserId
        );

        return session;
    }

    @Transactional(readOnly = true)
    public List<TrainingSession> getSessionsByExchangeIdSecure(
            Long exchangeId,
            String connectedUserId) {

        requireParticipant(exchangeId, connectedUserId);

        return getSessionsByExchangeId(exchangeId);
    }

    @Transactional
    public TrainingSession generateMeetingLinkSecure(
            Long sessionId,
            String connectedUserId) {

        TrainingSession session =
                getSessionForUpdate(sessionId, connectedUserId);

        return generateMeetingLink(session.getId());
    }

    @Transactional
    public TrainingSession startSessionSecure(
            Long sessionId,
            String connectedUserId) {

        TrainingSession session =
                getSessionForUpdate(sessionId, connectedUserId);

        return startSession(session.getId());
    }

    @Transactional
    public TrainingSession rescheduleSessionSecure(
            Long sessionId,
            LocalDateTime scheduledAt,
            Integer durationMinutes,
            String connectedUserId) {

        TrainingSession session =
                getSessionForUpdate(sessionId, connectedUserId);

        return rescheduleSession(
                session.getId(),
                scheduledAt,
                durationMinutes
        );
    }

    @Transactional
    public TrainingSession finishSessionSecure(
            Long sessionId,
            String connectedUserId) {

        TrainingSession session =
                getSessionForUpdate(sessionId, connectedUserId);

        return finishSession(session.getId());
    }


    @Transactional
    public TrainingSession confirmSessionSecure(
            Long sessionId,
            String connectedUserId) {

        TrainingSession session =
                getSessionForUpdate(sessionId, connectedUserId);
        Exchange exchange = requireParticipant(
                session.getExchangeId(),
                connectedUserId
        );

        session.confirmParticipationKeycloak(
                connectedUserId,
                exchange.getRequesterKeycloakId(),
                exchange.getReceiverKeycloakId()
        );

        if (session.getStatus() == SessionStatus.COMPLETED) {

            exchangeService.completeAndPublish(exchange);
        }

        return sessionRepository.save(session);
}

}
