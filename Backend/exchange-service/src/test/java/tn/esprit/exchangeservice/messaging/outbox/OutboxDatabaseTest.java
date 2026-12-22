package tn.esprit.exchangeservice.messaging.outbox;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.ExchangeServiceApplication;
import tn.esprit.exchangeservice.Repositories.ExchangeRepository;
import tn.esprit.exchangeservice.Services.ExchangeConcurrencyTest;
import tn.esprit.exchangeservice.Services.ExchangeService;
import tn.esprit.exchangeservice.client.SkillClient;
import tn.esprit.exchangeservice.messaging.ExchangeEventPublisher;
import tn.esprit.exchangeservice.messaging.RabbitTopology;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Outbox sur un vrai PostgreSQL : transaction, doublons, relais concurrents, reprise. Base de test (voir README.md). */
@EnabledIfEnvironmentVariable(named = "EXCHANGE_TEST_DB_URL", matches = ".+")
@SpringBootTest(classes = ExchangeServiceApplication.class,
        properties = {"eureka.client.enabled=false", "exchange.outbox.relay.enabled=false"})
class OutboxDatabaseTest {

    @DynamicPropertySource
    static void testDatabase(DynamicPropertyRegistry registry) {
        ExchangeConcurrencyTest.testDatabase(registry);
    }

    @Autowired private ExchangeOutbox outbox;
    @Autowired private OutboxRepository repository;
    @Autowired private ExchangeService exchangeService;
    @Autowired private ExchangeRepository exchanges;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactions;
    @Autowired private JsonMapper jsonMapper;
    @MockitoBean private ExchangeEventPublisher publisher;
    // Ce test ne touche jamais RabbitMQ
    @MockitoBean private RabbitTopology topology;
    @MockitoBean private SkillClient skillClient;

    private final String run = UUID.randomUUID().toString();

    @BeforeEach
    void setUp() {
        // Base réservée aux tests (nom vérifié) : la table peut être vidée
        jdbc.update("DELETE FROM outbox_events");
        when(publisher.publish(any(), any(), any(), any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM outbox_events");
        jdbc.update("DELETE FROM exchanges WHERE requester_keycloak_id LIKE ?", run + "%");
    }

    private OutboxRelay relay() {
        return new OutboxRelay(repository, publisher, topology, skillClient, jsonMapper, true, 7, Duration.ofSeconds(30), Duration.ofDays(30));
    }

    private void inTransaction(Runnable action) {
        new TransactionTemplate(transactions).executeWithoutResult(status -> action.run());
    }

    private List<Map<String, Object>> rows() {
        return jdbc.queryForList("SELECT event_id, routing_key, content_type, payload, status, attempts, last_error"
                + " FROM outbox_events ORDER BY id");
    }

    private Exchange pendingExchange() {
        Exchange exchange = new Exchange();
        exchange.setSkillId(3L);
        exchange.assignKeycloakParticipants(run + "-learner", run + "-teacher");
        return exchanges.save(exchange);
    }

    @Test
    void theEventIsSavedWithTheBusinessChangeOrNotAtAll() {
        Exchange exchange = pendingExchange();
        exchangeService.cancelSecureExchange(exchange.getId(), run + "-learner");

        List<Map<String, Object>> rows = rows();
        assertEquals(1, rows.size());
        assertEquals("exchange-cancelled-" + exchange.getId(), rows.get(0).get("event_id"));
        assertEquals("exchange.cancelled", rows.get(0).get("routing_key"));
        assertEquals("text/plain", rows.get(0).get("content_type"));
        assertEquals("{\"eventId\":\"exchange-cancelled-" + exchange.getId() + "\",\"exchangeId\":" + exchange.getId() + "}",
                rows.get(0).get("payload"));
        assertEquals("PENDING", rows.get(0).get("status"));

        // Transaction annulée : ni changement de statut, ni événement
        Exchange other = pendingExchange();
        assertThrows(IllegalStateException.class, () -> inTransaction(() -> {
            exchangeService.cancelSecureExchange(other.getId(), run + "-learner");
            throw new IllegalStateException("panne après l'annulation");
        }));
        assertEquals(1, rows().size());
        assertEquals("PENDING", exchanges.findById(other.getId()).orElseThrow().getStatus().name());
    }

    @Test
    void anEventCannotBeSavedOutsideATransactionNorTwice() {
        assertThrows(IllegalTransactionStateException.class, () -> outbox.exchangeCancelled(1L));
        assertEquals(0, rows().size());

        inTransaction(() -> outbox.exchangeCancelled(41L));
        inTransaction(() -> outbox.exchangeCancelled(41L));
        assertEquals(1, rows().size());
    }

    @Test
    void concurrentRelaysPublishEachEventExactlyOnce() throws Exception {
        inTransaction(() -> {
            for (long id = 1; id <= 60; id++) {
                outbox.exchangeCancelled(id);
            }
        });
        Map<String, AtomicInteger> sent = new ConcurrentHashMap<>();
        when(publisher.publish(any(), any(), any(), any())).thenAnswer(invocation -> {
            sent.computeIfAbsent(invocation.getArgument(0), key -> new AtomicInteger()).incrementAndGet();
            Thread.sleep(5);
            return Optional.empty();
        });

        ExecutorService pool = Executors.newFixedThreadPool(4);
        int published = 0;
        try {
            List<Callable<Integer>> relays = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                OutboxRelay relay = relay();
                relays.add(relay::publishPending);
            }
            for (Future<Integer> result : pool.invokeAll(relays)) {
                published += result.get();
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(60, published);
        assertEquals(60, sent.size());
        assertTrue(sent.values().stream().allMatch(count -> count.get() == 1), sent.toString());
        assertEquals(60, jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE status = 'PUBLISHED' AND attempts = 1", Integer.class));
    }

    @Test
    void aRelayStoppedMidWayIsReplacedOnceItsLeaseExpires() {
        inTransaction(() -> outbox.exchangeCancelled(42L));

        // Relais arrêté après la réservation : la ligne reste réservée…
        List<OutboxRepository.PendingEvent> claimed = repository.claim(10, Duration.ofSeconds(30), "relais-arrete");
        assertEquals(1, claimed.size());
        assertEquals(0, relay().publishPending());

        // …jusqu'à l'expiration de sa réservation
        jdbc.update("UPDATE outbox_events SET locked_until = now() - interval '1 second'");
        assertEquals(1, relay().publishPending());
        assertFalse(repository.markPublished(claimed.get(0).id(), "relais-arrete"));
        assertEquals("PUBLISHED", rows().get(0).get("status"));
    }

    @Test
    void aFailedPublicationIsRetriedLaterThenSucceeds() {
        inTransaction(() -> outbox.exchangeCancelled(43L));
        when(publisher.publish(any(), any(), any(), any()))
                .thenReturn(Optional.of("RabbitMQ indisponible : Connection refused"), Optional.empty());

        assertEquals(0, relay().publishPending());
        Map<String, Object> row = rows().get(0);
        assertEquals("PENDING", row.get("status"));
        assertEquals(1, row.get("attempts"));
        assertEquals("RabbitMQ indisponible : Connection refused", row.get("last_error"));
        Double wait = jdbc.queryForObject("SELECT extract(epoch FROM next_attempt_at - now()) FROM outbox_events", Double.class);
        assertTrue(wait > 3 && wait <= 5, String.valueOf(wait));

        // Pas encore l'heure du nouvel essai
        assertEquals(0, relay().publishPending());
        verify(publisher, times(1)).publish(any(), any(), any(), any());

        jdbc.update("UPDATE outbox_events SET next_attempt_at = now()");
        assertEquals(1, relay().publishPending());
        assertEquals("PUBLISHED", rows().get(0).get("status"));
        assertEquals(2, rows().get(0).get("attempts"));
        assertNull(rows().get(0).get("last_error"));
    }

    @Test
    void existingCompletedExchangesAreNotRepublished() {
        Exchange exchange = pendingExchange();
        exchange.accept();
        exchange.complete();
        exchanges.save(exchange);

        assertEquals(0, relay().publishPending());
        assertEquals(0, rows().size());
        verifyNoInteractions(publisher);
    }

    @Test
    void oldPublishedEventsArePurgedButPendingOnesAreKept() {
        inTransaction(() -> {
            outbox.exchangeCancelled(44L);
            outbox.exchangeCancelled(45L);
            outbox.exchangeCancelled(46L);
        });
        jdbc.update("UPDATE outbox_events SET status = 'PUBLISHED', published_at = now() - interval '31 days'"
                + " WHERE event_id = 'exchange-cancelled-44'");
        jdbc.update("UPDATE outbox_events SET status = 'PUBLISHED', published_at = now() - interval '2 days'"
                + " WHERE event_id = 'exchange-cancelled-45'");

        assertEquals(1, repository.purgePublished(Duration.ofDays(30)));
        assertEquals(List.of("exchange-cancelled-45", "exchange-cancelled-46"),
                rows().stream().map(row -> row.get("event_id")).toList());
        assertEquals(1L, ((Number) repository.backlog().get("pending")).longValue());
    }

    @Test
    void scriptMatchesTheEntityAndCanBeRunAgain() throws Exception {
        String script = Files.readString(Path.of("sql", "V003__outbox_events.sql"));
        List<Map<String, Object>> createdByHibernate = columns();
        List<String> indexes = indexes();
        assertEquals(14, createdByHibernate.size());

        jdbc.execute("DROP TABLE outbox_events");
        jdbc.execute(script);
        assertEquals(createdByHibernate, columns());
        assertEquals(indexes, indexes());

        inTransaction(() -> outbox.exchangeCancelled(47L));
        jdbc.execute(script);
        assertEquals(1, rows().size());
    }

    private List<Map<String, Object>> columns() {
        return jdbc.queryForList("""
                SELECT column_name, data_type, character_maximum_length, datetime_precision, is_nullable, is_identity
                FROM information_schema.columns WHERE table_name = 'outbox_events' ORDER BY column_name
                """);
    }

    private List<String> indexes() {
        return jdbc.queryForList("""
                SELECT regexp_replace(indexdef, ' ON .*\\(', ' (') FROM pg_indexes
                WHERE tablename = 'outbox_events' AND indexname <> 'outbox_events_pkey' ORDER BY indexname
                """, String.class);
    }
}
