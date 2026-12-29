package tn.esprit.exchangeservice.messaging.outbox;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import tn.esprit.exchangeservice.Entities.SessionStatus;
import tn.esprit.exchangeservice.Entities.TrainingSession;
import tn.esprit.exchangeservice.ExchangeServiceApplication;
import tn.esprit.exchangeservice.Repositories.ExchangeRepository;
import tn.esprit.exchangeservice.Repositories.TrainingSessionRepository;
import tn.esprit.exchangeservice.Services.ExchangeConcurrencyTest;
import tn.esprit.exchangeservice.Services.ExchangeService;
import tn.esprit.exchangeservice.client.SkillClient;
import tn.esprit.exchangeservice.dto.SkillDetailsResponse;
import tn.esprit.exchangeservice.messaging.ExchangeCompletedEvent;
import tn.esprit.exchangeservice.messaging.ExchangeEventPublisher;
import tn.esprit.exchangeservice.messaging.RabbitTopology;
import tn.esprit.exchangeservice.messaging.TestVhost;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * Publication réelle vers RabbitMQ, dans un vhost réservé aux tests (EXCHANGE_TEST_RABBIT_VHOST, nom contenant « test »).
 * Les pannes sont simulées par TcpProxy entre le service et le broker, qui n'est jamais arrêté.
 */
@EnabledIfEnvironmentVariable(named = "EXCHANGE_TEST_DB_URL", matches = ".+")
@EnabledIfEnvironmentVariable(named = "EXCHANGE_TEST_RABBIT_VHOST", matches = ".*test.*")
@SpringBootTest(classes = ExchangeServiceApplication.class,
        properties = {"eureka.client.enabled=false", "exchange.outbox.relay.enabled=false",
                "exchange.outbox.confirm-timeout=3s"})
class OutboxRabbitTest {

    private static final String CREDIT_QUEUE = RabbitTopology.CREDIT_QUEUE;
    private static final String RECOMMENDATION_QUEUE = RabbitTopology.RECOMMENDATION_QUEUE;

    private static TcpProxy proxy;
    private static CachingConnectionFactory direct;
    private static RabbitAdmin admin;
    private static RabbitTemplate reader;

    @DynamicPropertySource
    static void infrastructure(DynamicPropertyRegistry registry) throws Exception {
        ExchangeConcurrencyTest.testDatabase(registry);
        if (proxy == null) {
            proxy = new TcpProxy(TestVhost.HOST, TestVhost.PORT);
        }
        registry.add("spring.rabbitmq.host", () -> "127.0.0.1");
        registry.add("spring.rabbitmq.port", () -> proxy.port());
        registry.add("spring.rabbitmq.virtual-host", () -> TestVhost.NAME);
        registry.add("spring.rabbitmq.username", () -> TestVhost.USER);
        registry.add("spring.rabbitmq.password", () -> TestVhost.PASSWORD);
    }

    @BeforeAll
    static void connectDirectly() {
        // Connexion des tests eux-mêmes, sans le proxy : elle reste ouverte pendant les pannes simulées
        direct = TestVhost.connect();
        admin = new RabbitAdmin(direct);
        reader = new RabbitTemplate(direct);
    }

    @AfterAll
    static void disconnect() throws Exception {
        TestVhost.reset(admin);
        direct.destroy();
        proxy.close();
    }

    @Autowired private CachingConnectionFactory applicationConnection;
    @Autowired private OutboxRelay relay;
    @Autowired private ExchangeOutbox outbox;
    @Autowired private OutboxRepository repository;
    @Autowired private ExchangeEventPublisher publisher;
    @Autowired private RabbitTopology topology;
    @Autowired private OutboxHealthIndicator health;
    @Autowired private ExchangeService exchangeService;
    @Autowired private ExchangeRepository exchanges;
    @Autowired private TrainingSessionRepository sessions;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactions;
    @Autowired private JsonMapper jsonMapper;
    @MockitoBean private SkillClient skillClient;

    private final String run = UUID.randomUUID().toString();
    private final TopicExchange events = new TopicExchange(ExchangeEventPublisher.EXCHANGE, true, false);

    @BeforeEach
    void setUp() {
        // Vhost de test vide : aucun consommateur n'a encore démarré, aucune file n'existe
        TestVhost.reset(admin);
        jdbc.update("DELETE FROM outbox_events");
        when(skillClient.getSkillById(3L)).thenReturn(new SkillDetailsResponse(3L, "Cuisine"));
    }

    @AfterEach
    void tearDown() throws Exception {
        proxy.stop();
        proxy.start();
        jdbc.update("DELETE FROM outbox_events");
        jdbc.update("DELETE FROM training_sessions WHERE exchange_id IN"
                + " (SELECT id FROM exchanges WHERE requester_keycloak_id LIKE ?)", run + "%");
        jdbc.update("DELETE FROM exchanges WHERE requester_keycloak_id LIKE ?", run + "%");
    }

    private List<Message> drain(String queue) {
        List<Message> messages = new ArrayList<>();
        for (Message message = reader.receive(queue, 1500); message != null; message = reader.receive(queue, 300)) {
            messages.add(message);
        }
        return messages;
    }

    private Map<String, Object> row() {
        return jdbc.queryForMap("SELECT status, attempts, last_error FROM outbox_events");
    }

    private void dueNow() {
        jdbc.update("UPDATE outbox_events SET next_attempt_at = now()");
    }

    private Exchange exchange(boolean accepted) {
        Exchange exchange = new Exchange();
        exchange.setSkillId(3L);
        exchange.assignKeycloakParticipants(run + "-learner", run + "-teacher");
        if (accepted) {
            exchange.accept();
        }
        return exchanges.save(exchange);
    }

    @Test
    void businessActionsPublishTheExistingContracts() throws Exception {
        // Fin d'échange : séance terminée et confirmée par les deux participants
        Exchange completed = exchange(true);
        TrainingSession session = new TrainingSession(completed.getId(), LocalDateTime.now().minusHours(2), 60, null);
        ReflectionTestUtils.setField(session, "status", SessionStatus.COMPLETED);
        ReflectionTestUtils.setField(session, "requesterConfirmed", true);
        ReflectionTestUtils.setField(session, "receiverConfirmed", true);
        sessions.save(session);
        Instant before = Instant.now();
        exchangeService.completeSecureExchange(completed.getId(), run + "-learner");

        Exchange cancelled = exchange(false);
        exchangeService.cancelSecureExchange(cancelled.getId(), run + "-learner");

        assertEquals(2, relay.publishPending());

        List<Message> credit = drain(CREDIT_QUEUE);
        List<Message> recommendation = drain(RECOMMENDATION_QUEUE);
        assertEquals(2, credit.size());
        assertEquals(1, recommendation.size());

        Message done = credit.get(0);
        JsonNode body = jsonMapper.readTree(new String(done.getBody(), StandardCharsets.UTF_8));
        String id = String.valueOf(completed.getId());
        assertEquals(List.of("eventId", "exchangeId", "requesterId", "receiverId", "learnerId", "teacherId",
                "skillId", "skillName", "occurredAt"), List.copyOf(body.propertyNames()));
        assertEquals("exchange-completed-" + id, body.get("eventId").asString());
        assertEquals(completed.getId(), body.get("exchangeId").asLong());
        assertEquals(run + "-learner", body.get("requesterId").asString());
        assertEquals(run + "-teacher", body.get("receiverId").asString());
        assertEquals(run + "-learner", body.get("learnerId").asString());
        assertEquals(run + "-teacher", body.get("teacherId").asString());
        assertEquals(3, body.get("skillId").asLong());
        assertEquals("Cuisine", body.get("skillName").asString());
        Instant occurredAt = Instant.parse(body.get("occurredAt").asString());
        assertFalse(occurredAt.isBefore(before.minusSeconds(1)));
        assertEquals("application/json", done.getMessageProperties().getContentType());
        assertEquals("UTF-8", done.getMessageProperties().getContentEncoding());
        assertEquals("exchange-completed-" + id, done.getMessageProperties().getMessageId());
        assertEquals(MessageDeliveryMode.PERSISTENT, done.getMessageProperties().getReceivedDeliveryMode());
        assertEquals("exchange.completed", done.getMessageProperties().getReceivedRoutingKey());
        assertArrayEquals(done.getBody(), recommendation.get(0).getBody());

        Message refund = credit.get(1);
        String cid = String.valueOf(cancelled.getId());
        assertEquals("{\"eventId\":\"exchange-cancelled-" + cid + "\",\"exchangeId\":" + cid + "}",
                new String(refund.getBody(), StandardCharsets.UTF_8));
        assertEquals("text/plain", refund.getMessageProperties().getContentType());
        assertEquals("exchange.cancelled", refund.getMessageProperties().getReceivedRoutingKey());

        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE status = 'PUBLISHED'", Integer.class));
    }

    @Test
    void creditServiceQueueIsCreatedEvenIfOnlyRecommendationServiceHasStarted() throws Exception {
        // recommendation-service a démarré (sa file existe), credit-service jamais
        admin.declareExchange(events);
        Queue recommendation = new Queue(RECOMMENDATION_QUEUE, true, false, false);
        admin.declareQueue(recommendation);
        admin.declareBinding(BindingBuilder.bind(recommendation).to(events).with("exchange.completed"));
        assertNull(admin.getQueueInfo(CREDIT_QUEUE));

        inTransaction(() -> outbox.exchangeCompleted(completed(906L)));
        assertEquals(1, relay.publishPending());

        List<Message> credit = drain(CREDIT_QUEUE);
        assertEquals(1, credit.size());
        assertEquals("exchange-completed-906", credit.get(0).getMessageProperties().getMessageId());
        assertEquals(1, drain(RECOMMENDATION_QUEUE).size());
    }

    @Test
    void creditServiceStoppedThenRestartedReceivesEachEventOnce() throws Exception {
        // File créée, aucun consommateur : credit-service arrêté pendant la finalisation
        inTransaction(() -> outbox.exchangeCompleted(completed(907L)));
        inTransaction(() -> outbox.exchangeCancelled(908L));
        assertEquals(2, relay.publishPending());
        assertEquals(2, admin.getQueueInfo(CREDIT_QUEUE).getMessageCount());
        assertEquals(0, admin.getQueueInfo(CREDIT_QUEUE).getConsumerCount());

        // « Redémarrage » : nouvelle connexion, les messages durables sont toujours là, lus une seule fois
        direct.resetConnection();
        List<Message> received = drain(CREDIT_QUEUE);
        assertEquals(List.of("exchange-completed-907", "exchange-cancelled-908"),
                received.stream().map(message -> message.getMessageProperties().getMessageId()).toList());
        received.forEach(message -> assertEquals(MessageDeliveryMode.PERSISTENT,
                message.getMessageProperties().getReceivedDeliveryMode()));
        assertTrue(drain(CREDIT_QUEUE).isEmpty());
        assertEquals(1, drain(RECOMMENDATION_QUEUE).size());
    }

    @Test
    void aRemovedBindingIsRestoredBeforeTheNextPublication() throws Exception {
        inTransaction(() -> outbox.exchangeCancelled(909L));
        assertEquals(1, relay.publishPending());
        drain(CREDIT_QUEUE);

        admin.removeBinding(new Binding(CREDIT_QUEUE, Binding.DestinationType.QUEUE,
                ExchangeEventPublisher.EXCHANGE, "exchange.cancelled", null));
        inTransaction(() -> outbox.exchangeCancelled(910L));
        assertEquals(1, relay.publishPending());
        assertEquals("exchange-cancelled-910", drain(CREDIT_QUEUE).get(0).getMessageProperties().getMessageId());
    }

    @Test
    void aQueueThatCannotBeDeclaredBlocksItsEventsUntilFixed() throws Exception {
        // File existante avec une autre configuration : ni modifiée ni vidée
        admin.declareExchange(events);
        Queue different = new Queue(CREDIT_QUEUE, true, false, false);
        admin.declareQueue(different);
        admin.declareBinding(BindingBuilder.bind(different).to(events).with("exchange.cancelled"));

        Exchange exchange = exchange(false);
        exchangeService.cancelSecureExchange(exchange.getId(), run + "-learner");
        assertEquals(ExchangeStatus.CANCELLED, exchanges.findById(exchange.getId()).orElseThrow().getStatus());

        assertEquals(0, relay.publishPending());
        assertEquals("PENDING", row().get("status"));
        assertTrue(((String) row().get("last_error")).contains("PRECONDITION_FAILED"), row().toString());
        assertEquals(0, admin.getQueueInfo(CREDIT_QUEUE).getMessageCount());
        assertEquals("DOWN", health.health().getStatus().getCode());
        assertTrue(health.health().getDetails().get("topologyErrors").toString().contains("exchange.cancelled"));

        // Nouvel essai après correction : topologie revérifiée, événement publié, santé rétablie
        admin.deleteQueue(CREDIT_QUEUE);
        dueNow();
        assertEquals(1, relay.publishPending());
        assertEquals(1, drain(CREDIT_QUEUE).size());
        assertEquals("UP", health.health().getStatus().getCode());
    }

    @Test
    void anOutageNeitherBlocksTheUserNorLosesTheEvent() throws Exception {
        // Connexion déjà ouverte, puis coupée
        inTransaction(() -> outbox.exchangeCancelled(903L));
        assertEquals(1, relay.publishPending());
        drain(CREDIT_QUEUE);
        jdbc.update("DELETE FROM outbox_events");

        // Refuser les nouvelles connexions avant la négociation AMQP.
        Exchange exchange;
        var client = applicationConnection.getRabbitConnectionFactory();
        var original = client.getSocketConfigurator();
        try {
            client.setSocketConfigurator(socket -> {
                socket.close();
                throw new java.net.ConnectException("Connection refused");
            });
            proxy.stop();
            applicationConnection.resetConnection();
            exchange = exchange(false);
            exchangeService.cancelSecureExchange(exchange.getId(), run + "-learner");
            assertEquals(ExchangeStatus.CANCELLED, exchanges.findById(exchange.getId()).orElseThrow().getStatus());

            assertEquals(0, relay.publishPending());
            assertEquals("PENDING", row().get("status"));
            assertTrue(((String) row().get("last_error")).startsWith("RabbitMQ indisponible"), row().toString());
        } finally {
            client.setSocketConfigurator(original);
            proxy.start();
            applicationConnection.resetConnection();
        }
        dueNow();
        assertEquals(1, relay.publishPending());
        List<Message> received = drain(CREDIT_QUEUE);
        assertEquals(1, received.size());
        assertEquals("exchange-cancelled-" + exchange.getId(), received.get(0).getMessageProperties().getMessageId());
    }

    @Test
    void concurrentRelaysSendEachEventOnce() throws Exception {
        inTransaction(() -> {
            for (long id = 1000; id < 1040; id++) {
                outbox.exchangeCancelled(id);
            }
        });
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Integer>> relays = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                OutboxRelay instance = new OutboxRelay(repository, publisher, topology, skillClient, jsonMapper,
                        true, 5, Duration.ofSeconds(30), Duration.ofDays(30));
                relays.add(instance::publishPending);
            }
            int published = 0;
            for (Future<Integer> result : pool.invokeAll(relays)) {
                published += result.get();
            }
            // Le broker peut retourner NO_ROUTE pendant la mise en place des liaisons.
            // Seuls les retours explicites ont droit à une reprise, comme lors du poll suivant.
            if (published < 40) {
                int returned = jdbc.update("""
                        UPDATE outbox_events SET next_attempt_at = now()
                        WHERE status = 'PENDING' AND attempts = 1 AND lease_token IS NULL
                          AND last_error = 'non routé : NO_ROUTE'
                        """);
                assertEquals(40 - published, returned, "Échec autre qu'un retour NO_ROUTE");
                for (Future<Integer> result : pool.invokeAll(relays)) {
                    published += result.get();
                }
            }
            assertEquals(40, published);
            assertEquals(40, jdbc.queryForObject(
                    "SELECT count(*) FROM outbox_events WHERE status = 'PUBLISHED'", Integer.class));
        } finally {
            pool.shutdownNow();
        }

        List<Message> received = drain(CREDIT_QUEUE);
        Set<String> ids = new HashSet<>();
        received.forEach(message -> ids.add(message.getMessageProperties().getMessageId()));
        assertEquals(40, received.size());
        assertEquals(40, ids.size());
        for (long id = 1000; id < 1040; id++) {
            assertTrue(ids.contains("exchange-cancelled-" + id), "Événement manquant " + id);
        }
    }

    @Test
    void duplicatesAreLimitedAndKeepTheSameEventId() throws Exception {
        inTransaction(() -> outbox.exchangeCancelled(904L));
        inTransaction(() -> outbox.exchangeCancelled(904L));
        assertEquals(1, relay.publishPending());
        assertEquals(0, relay.publishPending());
        List<Message> once = drain(CREDIT_QUEUE);
        assertEquals(1, once.size());

        // Confirmation perdue (cas du « au moins une fois ») : le second envoi porte le même eventId
        jdbc.update("UPDATE outbox_events SET status = 'PENDING', next_attempt_at = now()");
        assertEquals(1, relay.publishPending());
        List<Message> again = drain(CREDIT_QUEUE);
        assertEquals(1, again.size());
        assertArrayEquals(once.get(0).getBody(), again.get(0).getBody());
        assertEquals("exchange-cancelled-904", again.get(0).getMessageProperties().getMessageId());
    }

    private static ExchangeCompletedEvent completed(long id) {
        return new ExchangeCompletedEvent("exchange-completed-" + id, id, "learner", "teacher", "learner", "teacher",
                3L, null, Instant.now());
    }

    private void inTransaction(Runnable action) {
        new TransactionTemplate(transactions).executeWithoutResult(status -> action.run());
    }
}
