package tn.esprit.exchangeservice.Services;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tn.esprit.exchangeservice.Controllers.ExchangeController;
import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import tn.esprit.exchangeservice.Entities.SessionStatus;
import tn.esprit.exchangeservice.Entities.TrainingSession;
import tn.esprit.exchangeservice.Exceptions.GlobalExceptionHandler;
import tn.esprit.exchangeservice.Repositories.ExchangeRepository;
import tn.esprit.exchangeservice.Repositories.TrainingSessionRepository;
import tn.esprit.exchangeservice.client.CreditClient;
import tn.esprit.exchangeservice.client.SkillClient;
import tn.esprit.exchangeservice.messaging.ExchangeCompletedEvent;
import tn.esprit.exchangeservice.messaging.outbox.ExchangeOutbox;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** La fin d'un échange (et donc le transfert des crédits) exige les deux confirmations. */
class ExchangeCompletionTest {

    private final ExchangeRepository repository = mock(ExchangeRepository.class);
    private final TrainingSessionRepository sessions = mock(TrainingSessionRepository.class);
    private final ExchangeOutbox outbox = mock(ExchangeOutbox.class);
    private final ExchangeService service = new ExchangeService(
            repository, sessions, mock(SkillClient.class), outbox,
            mock(CreditClient.class), new BigDecimal("1.00"));
    private final TrainingSessionService sessionService =
            new TrainingSessionService(sessions, repository, service);

    private final Exchange exchange = new Exchange();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(exchange, "id", 7L);
        exchange.setSkillId(3L);
        exchange.assignKeycloakParticipants("learner", "teacher");
        exchange.accept();
        when(repository.findWithLockById(7L)).thenReturn(Optional.of(exchange));
        when(repository.findById(7L)).thenReturn(Optional.of(exchange));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(sessions.save(any())).thenAnswer(i -> i.getArgument(0));
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
        SecurityContextHolder.clearContext();
    }

    @Test
    void cannotCompleteWithoutSession() {
        assertCompletionRefused();
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"SCHEDULED", "IN_PROGRESS", "AWAITING_CONFIRMATION", "CANCELLED"})
    void cannotCompleteBeforeConfirmations(SessionStatus status) {
        session(status);
        assertCompletionRefused();
    }

    @ParameterizedTest
    @ValueSource(strings = {"learner", "teacher"})
    void oneConfirmationIsNotEnough(String user) {
        session(SessionStatus.AWAITING_CONFIRMATION);
        sessionService.confirmSessionSecure(9L, user);
        assertCompletionRefused();
    }

    @Test
    void sameParticipantCannotConfirmTwice() {
        session(SessionStatus.AWAITING_CONFIRMATION);
        sessionService.confirmSessionSecure(9L, "learner");

        assertThrows(IllegalStateException.class,
                () -> sessionService.confirmSessionSecure(9L, "learner"));
        assertCompletionRefused();
    }

    @Test
    void completedSessionWithoutBothConfirmationsIsRefused() {
        TrainingSession session = session(SessionStatus.COMPLETED);
        ReflectionTestUtils.setField(session, "requesterConfirmed", true);
        assertCompletionRefused();
    }

    @Test
    void bothConfirmationsCompleteOnceEvenIfRepeated() {
        confirmBoth();
        assertEquals(ExchangeStatus.COMPLETED, exchange.getStatus());
        // Enregistré dans la transaction de la confirmation, avec le contrat attendu par les consommateurs
        verify(outbox).exchangeCompleted(argThat(event -> event.eventId().equals("exchange-completed-7")
                && event.exchangeId() == 7L && event.learnerId().equals("learner")
                && event.teacherId().equals("teacher") && event.skillId() == 3L && event.skillName() == null));
        LocalDateTime completedAt = exchange.getCompletedAt();

        // Nouvelles tentatives : /complete est sans effet, la confirmation est refusée
        assertSame(exchange, service.completeSecureExchange(7L, "learner"));
        assertSame(exchange, service.completeSecureExchange(7L, "learner"));
        assertThrows(IllegalStateException.class,
                () -> sessionService.confirmSessionSecure(9L, "teacher"));

        commit();
        verify(outbox, times(1)).exchangeCompleted(any(ExchangeCompletedEvent.class));
        verifyNoMoreInteractions(outbox);
        assertEquals(completedAt, exchange.getCompletedAt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"teacher", "stranger"})
    void onlyLearnerCanCallComplete(String user) {
        assertThrows(SecurityException.class, () -> service.completeSecureExchange(7L, user));

        confirmBoth();
        assertThrows(SecurityException.class, () -> service.completeSecureExchange(7L, user));
        assertThrows(SecurityException.class, () -> service.completeSecureExchange(7L, null));
    }

    @ParameterizedTest
    @EnumSource(value = ExchangeStatus.class, names = {"PENDING", "REJECTED", "CANCELLED"})
    void otherStatusesCannotBeCompleted(ExchangeStatus status) {
        ReflectionTestUtils.setField(exchange, "status", status);

        assertThrows(IllegalStateException.class, () -> service.completeSecureExchange(7L, "learner"));
        assertEquals(status, exchange.getStatus());
        assertNothingPublished();
    }

    @Test
    void numericVariantFollowsTheSameRule() {
        exchange.setRequesterId(1L);
        assertThrows(IllegalStateException.class, () -> service.completeExchange(7L, 1L));
        assertNothingPublished();

        confirmBoth();
        service.completeExchange(7L, 1L);
        commit();
        // Déjà terminé par la double confirmation : aucun second événement
        verify(outbox, times(1)).exchangeCompleted(any(ExchangeCompletedEvent.class));
    }

    @Test
    void completeEndpointAnswers409ThenSucceedsOnceConfirmed() throws Exception {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject("learner").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new ExchangeController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();

        mvc.perform(patch("/api/exchanges/7/complete"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").isNotEmpty());

        confirmBoth();
        mvc.perform(patch("/api/exchanges/7/complete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    private void assertCompletionRefused() {
        assertThrows(IllegalStateException.class, () -> service.completeSecureExchange(7L, "learner"));
        assertEquals(ExchangeStatus.ACCEPTED, exchange.getStatus());
        assertNull(exchange.getCompletedAt());
        verify(repository, never()).save(any());
        assertNothingPublished();
    }

    private void assertNothingPublished() {
        commit();
        verifyNoInteractions(outbox);
    }

    private void confirmBoth() {
        session(SessionStatus.AWAITING_CONFIRMATION);
        sessionService.confirmSessionSecure(9L, "learner");
        sessionService.confirmSessionSecure(9L, "teacher");
    }

    private TrainingSession session(SessionStatus status) {
        TrainingSession session = new TrainingSession(7L, LocalDateTime.now().plusDays(1), 60, null);
        ReflectionTestUtils.setField(session, "id", 9L);
        ReflectionTestUtils.setField(session, "status", status);
        when(sessions.findByExchangeId(7L)).thenReturn(List.of(session));
        when(sessions.findExchangeIdBySessionId(9L)).thenReturn(Optional.of(7L));
        when(sessions.findById(9L)).thenReturn(Optional.of(session));
        return session;
    }

    private void commit() {
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);
    }
}
