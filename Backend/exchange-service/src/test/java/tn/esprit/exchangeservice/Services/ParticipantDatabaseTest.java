package tn.esprit.exchangeservice.Services;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.ExchangeServiceApplication;
import tn.esprit.exchangeservice.Repositories.ExchangeRepository;
import tn.esprit.exchangeservice.Repositories.ParticipantRepository;
import tn.esprit.exchangeservice.dto.PartnerResponse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Table participants sur un vrai PostgreSQL. Même base de test qu'ExchangeConcurrencyTest (voir README.md). */
@EnabledIfEnvironmentVariable(named = "EXCHANGE_TEST_DB_URL", matches = ".+")
@SpringBootTest(classes = ExchangeServiceApplication.class, properties = "eureka.client.enabled=false")
class ParticipantDatabaseTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");

    @DynamicPropertySource
    static void testDatabase(DynamicPropertyRegistry registry) {
        ExchangeConcurrencyTest.testDatabase(registry);
    }

    @Autowired private ParticipantService service;
    @Autowired private ParticipantRepository participants;
    @Autowired private ExchangeRepository exchanges;
    @Autowired private JdbcTemplate jdbc;

    // Préfixe propre au test : les autres lignes de la base ne sont pas touchées
    private final String run = UUID.randomUUID().toString();
    private final String me = run + "-me";

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM exchanges WHERE requester_keycloak_id LIKE ?", run + "%");
        jdbc.update("DELETE FROM participants WHERE keycloak_id LIKE ?", run + "%");
    }

    @Test
    void returnsEachPartnerOfMyExchangesOnce() {
        for (String id : List.of("-me", "-teacher", "-learner", "-stranger")) {
            participants.record(run + id, "Prénom" + id, "Nom", NOW);
        }
        exchange(me, run + "-teacher", 1L);
        exchange(me, run + "-teacher", 2L);
        exchange(run + "-learner", me, 3L);
        exchange(me, run + "-absent", 4L);
        exchange(run + "-stranger", run + "-teacher", 5L);

        List<PartnerResponse> partners = service.getPartners(me);

        assertEquals(2, partners.size());
        assertEquals(Set.of(run + "-teacher", run + "-learner"),
                partners.stream().map(PartnerResponse::keycloakId).collect(Collectors.toSet()));
        assertEquals(List.of(), service.getPartners(run + "-inconnu"));
    }

    @Test
    void onlyANewerTokenChangesTheName() {
        participants.record(me, "Lina", "Ben Ali", NOW);
        participants.record(me, "Ancien", "Nom", NOW.minusSeconds(60));
        assertEquals("Ben Ali", lastName());

        participants.record(me, "Lina", "Trabelsi", NOW.plusSeconds(60));
        assertEquals("Trabelsi", lastName());

        participants.record(me, null, "Trabelsi", NOW.plusSeconds(120));
        assertNull(jdbc.queryForObject("SELECT first_name FROM participants WHERE keycloak_id = ?", String.class, me));
    }

    @Test
    void simultaneousFirstVisitsCreateOneRow() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            Callable<Void> visit = () -> {
                participants.record(me, "Lina", "Ben Ali", NOW);
                return null;
            };
            for (Future<Void> result : pool.invokeAll(Collections.nCopies(8, visit))) {
                result.get();
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals("Ben Ali", lastName());
    }

    @Test
    void scriptMatchesTheEntityAndCanBeRunAgain() throws Exception {
        String script = Files.readString(Path.of("sql", "V002__participants.sql"));
        List<Map<String, Object>> createdByHibernate = columns();
        assertEquals(4, createdByHibernate.size());

        jdbc.execute("DROP TABLE participants");
        jdbc.execute(script);
        assertEquals(createdByHibernate, columns());

        participants.record(me, "Lina", "Ben Ali", NOW);
        jdbc.execute(script);
        assertEquals("Ben Ali", lastName());
    }

    private String lastName() {
        return jdbc.queryForObject("SELECT last_name FROM participants WHERE keycloak_id = ?", String.class, me);
    }

    private void exchange(String requester, String receiver, Long skillId) {
        Exchange exchange = new Exchange();
        exchange.setSkillId(skillId);
        exchange.assignKeycloakParticipants(requester, receiver);
        exchanges.save(exchange);
    }

    private List<Map<String, Object>> columns() {
        return jdbc.queryForList("""
                SELECT c.column_name, c.data_type, c.character_maximum_length, c.datetime_precision, c.is_nullable,
                       k.column_name IS NOT NULL AS primary_key
                FROM information_schema.columns c
                LEFT JOIN information_schema.key_column_usage k
                       ON k.table_name = c.table_name AND k.column_name = c.column_name
                WHERE c.table_name = 'participants'
                ORDER BY c.column_name
                """);
    }
}
