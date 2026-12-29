package tn.esprit.exchangeservice.messaging;

import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.TreeSet;
import java.util.Set;

/**
 * Vhost RabbitMQ réservé aux tests (EXCHANGE_TEST_RABBIT_VHOST, nom contenant « test »).
 * Seuls ses propres objets sont supprimés entre deux tests ; les autres vhosts ne sont jamais touchés.
 */
public final class TestVhost {

    public static final String HOST = System.getenv().getOrDefault("EXCHANGE_TEST_RABBIT_HOST", "localhost");
    public static final int PORT = Integer.parseInt(System.getenv().getOrDefault("EXCHANGE_TEST_RABBIT_PORT", "5672"));
    public static final String NAME = System.getenv("EXCHANGE_TEST_RABBIT_VHOST");
    public static final String USER = System.getenv().getOrDefault("EXCHANGE_TEST_RABBIT_USERNAME", "guest");
    public static final String PASSWORD = System.getenv().getOrDefault("EXCHANGE_TEST_RABBIT_PASSWORD", "guest");
    private static final String API = System.getenv().getOrDefault("EXCHANGE_TEST_RABBIT_API", "http://localhost:15672/api");

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private TestVhost() {
    }

    public static CachingConnectionFactory connect() {
        if (NAME == null || !NAME.contains("test")) {
            throw new IllegalStateException("EXCHANGE_TEST_RABBIT_VHOST doit désigner un vhost de test");
        }
        CachingConnectionFactory factory = new CachingConnectionFactory(HOST, PORT);
        factory.setVirtualHost(NAME);
        factory.setUsername(USER);
        factory.setPassword(PASSWORD);
        return factory;
    }

    /** Remet le vhost de test à vide pour les objets d'exchange-service et de ses consommateurs. */
    public static void reset(RabbitAdmin admin) {
        admin.deleteQueue(RabbitTopology.CREDIT_QUEUE);
        admin.deleteQueue(RabbitTopology.CREDIT_DLQ);
        admin.deleteQueue(RabbitTopology.RECOMMENDATION_QUEUE);
        admin.deleteExchange(RabbitTopology.CREDIT_DLX);
        admin.deleteExchange(ExchangeEventPublisher.EXCHANGE);
    }

    /** Lecture par l'API de gestion : file, exchange ou liste de bindings du vhost de test. */
    public static JsonNode get(String kind, String name) throws Exception {
        String vhost = URLEncoder.encode(NAME, StandardCharsets.UTF_8);
        String path = name == null ? "/" + kind + "/" + vhost
                : "/" + kind + "/" + vhost + "/" + URLEncoder.encode(name, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(API + path))
                .header("Authorization", "Basic " + Base64.getEncoder()
                        .encodeToString((USER + ":" + PASSWORD).getBytes(StandardCharsets.UTF_8)))
                .build();
        return JSON.readTree(HTTP.send(request, HttpResponse.BodyHandlers.ofString()).body());
    }

    /** Bindings du vhost de test, hors exchange par défaut : « source -> file [clé] ». */
    public static Set<String> bindings() throws Exception {
        Set<String> bindings = new TreeSet<>();
        for (JsonNode binding : get("bindings", null)) {
            if (!binding.get("source").asString().isEmpty()) {
                bindings.add(binding.get("source").asString() + " -> " + binding.get("destination").asString()
                        + " [" + binding.get("routing_key").asString() + "]");
            }
        }
        return bindings;
    }
}
