package tn.esprit.exchangeservice.messaging;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.JsonNode;

import java.net.ServerSocket;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static tn.esprit.exchangeservice.messaging.RabbitTopology.*;

/** Déclarations de RabbitTopology dans le vhost de test, comparées à celles de credit-service et recommendation-service. */
@EnabledIfEnvironmentVariable(named = "EXCHANGE_TEST_RABBIT_VHOST", matches = ".*test.*")
class RabbitTopologyTest {

    private static CachingConnectionFactory factory;
    private static RabbitAdmin admin;
    private static RabbitTemplate template;
    private static RabbitTopology topology;

    @BeforeAll
    static void connect() {
        factory = TestVhost.connect();
        admin = new RabbitAdmin(factory);
        template = new RabbitTemplate(factory);
        topology = new RabbitTopology(template);
    }

    @AfterAll
    static void disconnect() {
        TestVhost.reset(admin);
        factory.destroy();
    }

    @BeforeEach
    void emptyVhost() {
        TestVhost.reset(admin);
    }

    /** Copie exacte de credit-service/config/RabbitConfig.java. */
    private static void declareLikeCreditService() {
        TopicExchange events = ExchangeBuilder.topicExchange("skillswap.events").durable(true).build();
        DirectExchange dlx = ExchangeBuilder.directExchange("credit-service.dlx").durable(true).build();
        Queue queue = QueueBuilder.durable("credit-service.queue")
                .withArgument("x-dead-letter-exchange", "credit-service.dlx")
                .withArgument("x-dead-letter-routing-key", "credit-service.dead")
                .build();
        Queue dlq = QueueBuilder.durable("credit-service.dlq").build();
        admin.declareExchange(events);
        admin.declareExchange(dlx);
        admin.declareQueue(queue);
        admin.declareQueue(dlq);
        admin.declareBinding(BindingBuilder.bind(dlq).to(dlx).with("credit-service.dead"));
        for (String key : new String[] {"user.registered", "user.deleted", "exchange.completed", "exchange.cancelled"}) {
            admin.declareBinding(BindingBuilder.bind(queue).to(events).with(key));
        }
    }

    /** Équivalent de recommendation-service/app/rabbitmq.py (aio_pika : durable=True, sans argument). */
    private static void declareLikeRecommendationService() {
        TopicExchange events = new TopicExchange("skillswap.events", true, false);
        Queue queue = new Queue("recommendation.exchange.queue", true, false, false);
        admin.declareExchange(events);
        admin.declareQueue(queue);
        admin.declareBinding(BindingBuilder.bind(queue).to(events).with("exchange.completed"));
    }

    private static Map<String, Object> arguments(String queue) throws Exception {
        JsonNode node = TestVhost.get("queues", queue);
        assertTrue(node.get("durable").asBoolean(), queue);
        assertFalse(node.get("auto_delete").asBoolean(), queue);
        assertFalse(node.get("exclusive").asBoolean(), queue);
        // The effective queue type is separate from optional declaration arguments.
        assertEquals("classic", node.get("type").asString(), queue);
        Map<String, Object> args = new java.util.TreeMap<>(tools.jackson.databind.json.JsonMapper.builder().build()
                .convertValue(node.get("arguments"), Map.class));
        if (args.containsKey("x-queue-type")) {
            assertEquals("classic", args.remove("x-queue-type"), queue);
        }
        return args;
    }

    @Test
    void createsTheConsumersTopologyOnAnEmptyVhost() throws Exception {
        assertEquals(Optional.empty(), topology.ensure("exchange.completed"));
        assertEquals(Optional.empty(), topology.ensure("exchange.cancelled"));

        assertEquals(Map.of("x-dead-letter-exchange", "credit-service.dlx",
                "x-dead-letter-routing-key", "credit-service.dead"), arguments(CREDIT_QUEUE));
        assertEquals(Map.of(), arguments(CREDIT_DLQ));
        assertEquals(Map.of(), arguments(RECOMMENDATION_QUEUE));
        JsonNode events = TestVhost.get("exchanges", "skillswap.events");
        assertEquals("topic", events.get("type").asString());
        assertTrue(events.get("durable").asBoolean());
        assertEquals("direct", TestVhost.get("exchanges", CREDIT_DLX).get("type").asString());
        assertEquals(Set.of(
                "credit-service.dlx -> credit-service.dlq [credit-service.dead]",
                "skillswap.events -> credit-service.queue [exchange.cancelled]",
                "skillswap.events -> credit-service.queue [exchange.completed]",
                "skillswap.events -> recommendation.exchange.queue [exchange.completed]"), TestVhost.bindings());
        assertTrue(topology.failures().isEmpty());
    }

    @Test
    void matchesTheConsumersOwnDeclarationsInBothOrders() throws Exception {
        // Les consommateurs d'abord, puis exchange-service
        declareLikeCreditService();
        declareLikeRecommendationService();
        Set<String> before = TestVhost.bindings();
        assertEquals(Optional.empty(), topology.ensure("exchange.completed"));
        assertEquals(Optional.empty(), topology.ensure("exchange.cancelled"));
        assertEquals(before, TestVhost.bindings());

        // exchange-service d'abord, puis les consommateurs : aucune déclaration refusée
        TestVhost.reset(admin);
        assertEquals(Optional.empty(), topology.ensure("exchange.completed"));
        assertDoesNotThrow(RabbitTopologyTest::declareLikeCreditService);
        assertDoesNotThrow(RabbitTopologyTest::declareLikeRecommendationService);
        assertTrue(TestVhost.bindings().containsAll(Set.of(
                "skillswap.events -> credit-service.queue [user.registered]",
                "skillswap.events -> credit-service.queue [user.deleted]")));
    }

    @Test
    void keepsTheMessagesOfAnExistingQueue() {
        declareLikeCreditService();
        for (int i = 0; i < 3; i++) {
            template.convertAndSend("", CREDIT_QUEUE, "message " + i);
        }
        assertEquals(Optional.empty(), topology.ensure("exchange.cancelled"));
        assertEquals(3, admin.getQueueInfo(CREDIT_QUEUE).getMessageCount());
    }

    @Test
    void rejectedMessagesReachTheDeadLetterQueue() {
        assertEquals(Optional.empty(), topology.ensure("exchange.cancelled"));
        template.convertAndSend("skillswap.events", "exchange.cancelled", "{}");
        template.execute(channel -> {
            channel.basicReject(channel.basicGet(CREDIT_QUEUE, false).getEnvelope().getDeliveryTag(), false);
            return null;
        });
        assertEquals(0, admin.getQueueInfo(CREDIT_QUEUE).getMessageCount());
        assertEquals(1, admin.getQueueInfo(CREDIT_DLQ).getMessageCount());
    }

    @Test
    void aDifferentExistingQueueIsReportedAndLeftUntouched() throws Exception {
        admin.declareExchange(new TopicExchange("skillswap.events", true, false));
        admin.declareQueue(new Queue(CREDIT_QUEUE, true, false, false));
        template.convertAndSend("", CREDIT_QUEUE, "déjà là");

        Optional<String> problem = topology.ensure("exchange.cancelled");
        assertTrue(problem.orElseThrow().startsWith("topologie RabbitMQ refusée"), problem.get());
        assertTrue(problem.get().contains("PRECONDITION_FAILED"), problem.get());
        assertEquals(problem.get(), topology.failures().get("exchange.cancelled").error());
        assertEquals(Map.of(), arguments(CREDIT_QUEUE));
        assertEquals(1, admin.getQueueInfo(CREDIT_QUEUE).getMessageCount());

        // Corrigée, la vérification suivante réussit et efface l'erreur
        admin.deleteQueue(CREDIT_QUEUE);
        assertEquals(Optional.empty(), topology.ensure("exchange.cancelled"));
        assertTrue(topology.failures().isEmpty());
    }

    @Test
    void anUnreachableBrokerIsReported() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        CachingConnectionFactory nowhere = new CachingConnectionFactory("127.0.0.1", closedPort);
        try {
            RabbitTopology unreachable = new RabbitTopology(new RabbitTemplate(nowhere));
            assertTrue(unreachable.ensure("exchange.completed").orElseThrow().startsWith("RabbitMQ indisponible"));
            assertTrue(unreachable.failures().containsKey("exchange.completed"));
        } finally {
            nowhere.destroy();
        }
    }
}
