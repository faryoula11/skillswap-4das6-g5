package tn.esprit.exchangeservice.Services;

import feign.FeignException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import tn.esprit.exchangeservice.Exceptions.CreditServiceUnavailableException;
import tn.esprit.exchangeservice.Entities.SessionStatus;
import tn.esprit.exchangeservice.Entities.TrainingSession;
import tn.esprit.exchangeservice.Repositories.ExchangeRepository;
import tn.esprit.exchangeservice.Repositories.TrainingSessionRepository;
import tn.esprit.exchangeservice.client.CreditClient;
import tn.esprit.exchangeservice.client.SkillClient;
import tn.esprit.exchangeservice.messaging.ExchangeCompletedEvent;
import tn.esprit.exchangeservice.messaging.ExchangeEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ExchangeServiceCreditTest {

    private static final String TOKEN = "Bearer token";

    private final ExchangeRepository repository = mock(ExchangeRepository.class);
    private final TrainingSessionRepository sessions = mock(TrainingSessionRepository.class);
    private final CreditClient creditClient = mock(CreditClient.class);
    private final ExchangeEventPublisher publisher = mock(ExchangeEventPublisher.class);
    private final ExchangeService service = new ExchangeService(
            repository, sessions, mock(SkillClient.class), publisher, creditClient, new BigDecimal("1.00"));

    private final Exchange exchange = new Exchange();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(exchange, "id", 7L);
        exchange.setSkillId(3L);
        exchange.assignKeycloakParticipants("learner", "teacher");
        when(repository.findWithLockById(7L)).thenReturn(Optional.of(exchange));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void acceptHoldsLearnerCredits() {
        Exchange result = service.acceptSecureExchange(7L, "teacher", TOKEN);

        assertEquals(ExchangeStatus.ACCEPTED, result.getStatus());
        var order = inOrder(creditClient);
        order.verify(creditClient).ensureMyWallet(TOKEN);
        order.verify(creditClient).reserveCredits(TOKEN, new CreditClient.HoldRequest(
                7L, "learner", "teacher", new BigDecimal("1.00"), "exchange-accepted-7"));
    }

    @ParameterizedTest
    @CsvSource({
            "402, InsufficientCreditsException",
            "404, IllegalStateException",
            "409, IllegalStateException",
            "503, CreditServiceUnavailableException",
            "-1, CreditServiceUnavailableException"
    })
    void failedHoldPreventsAcceptance(int status, String expected) {
        FeignException error = mock(FeignException.class);
        when(error.status()).thenReturn(status);
        doThrow(error).when(creditClient).reserveCredits(any(), any());

        RuntimeException thrown = assertThrows(RuntimeException.class,
                () -> service.acceptSecureExchange(7L, "teacher", TOKEN));

        assertEquals(expected, thrown.getClass().getSimpleName());
        verify(repository, never()).save(any());
    }

    @Test
    void unavailableWalletLookupPreventsHold() {
        FeignException error = mock(FeignException.class);
        when(error.status()).thenReturn(-1);
        doThrow(error).when(creditClient).ensureMyWallet(any());

        assertThrows(CreditServiceUnavailableException.class,
                () -> service.acceptSecureExchange(7L, "teacher", TOKEN));
        verify(creditClient, never()).reserveCredits(any(), any());
    }

    @Test
    void onlyTeacherCanTriggerHold() {
        assertThrows(SecurityException.class,
                () -> service.acceptSecureExchange(7L, "learner", TOKEN));
        verifyNoInteractions(creditClient);
    }

    @Test
    void alreadyAcceptedExchangeDoesNotCallCreditService() {
        exchange.accept();
        assertThrows(IllegalStateException.class,
                () -> service.acceptSecureExchange(7L, "teacher", TOKEN));
        verifyNoInteractions(creditClient);
    }

    @Test
    void rejectRefundsPossibleOrphanHoldAfterCommit() {
        service.rejectSecureExchange(7L, "teacher");
        verifyNoInteractions(publisher);

        commit();
        verify(publisher).publishCancelled(7L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"learner", "teacher"})
    void eitherParticipantCancelsAcceptedExchange(String user) {
        exchange.accept();
        TrainingSession session = session(SessionStatus.SCHEDULED);

        service.cancelSecureExchange(7L, user);

        assertEquals(ExchangeStatus.CANCELLED, exchange.getStatus());
        assertEquals(SessionStatus.CANCELLED, session.getStatus());
        verifyNoInteractions(publisher);
        commit();
        verify(publisher).publishCancelled(7L);
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class,
            names = {"IN_PROGRESS", "AWAITING_CONFIRMATION", "COMPLETED"})
    void cannotCancelOnceSessionStarted(SessionStatus status) {
        exchange.accept();
        session(status);

        assertThrows(IllegalStateException.class,
                () -> service.cancelSecureExchange(7L, "learner"));
        commit();
        verifyNoInteractions(publisher);
    }

    @Test
    void cancelChecksWhoIsAsking() {
        assertThrows(SecurityException.class,
                () -> service.cancelSecureExchange(7L, "teacher"));
        exchange.accept();
        assertThrows(SecurityException.class,
                () -> service.cancelSecureExchange(7L, "stranger"));
    }

    @Test
    void bothConfirmationsCompleteExchangeAndPublishEvent() {
        exchange.accept();
        TrainingSession session = session(SessionStatus.AWAITING_CONFIRMATION);
        when(repository.findById(7L)).thenReturn(Optional.of(exchange));
        when(sessions.findExchangeIdBySessionId(9L)).thenReturn(Optional.of(7L));
        when(sessions.findById(9L)).thenReturn(Optional.of(session));
        var sessionService = new TrainingSessionService(sessions, repository, service);

        sessionService.confirmSessionSecure(9L, "learner");
        assertEquals(ExchangeStatus.ACCEPTED, exchange.getStatus());
        sessionService.confirmSessionSecure(9L, "teacher");

        assertEquals(ExchangeStatus.COMPLETED, exchange.getStatus());
        commit();
        verify(publisher, times(1)).publishCompleted(any(ExchangeCompletedEvent.class));
    }

    private TrainingSession session(SessionStatus status) {
        TrainingSession session = new TrainingSession(
                7L, LocalDateTime.now().plusDays(1), 60, null);
        ReflectionTestUtils.setField(session, "status", status);
        when(sessions.findByExchangeId(7L)).thenReturn(List.of(session));
        return session;
    }

    private void commit() {
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);
    }
}
