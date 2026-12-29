package tn.esprit.exchangeservice.Services;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.ExchangeServiceApplication;
import tn.esprit.exchangeservice.Repositories.ExchangeRepository;
import tn.esprit.exchangeservice.client.SkillClient;
import tn.esprit.exchangeservice.dto.SkillOfferPage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Demandes simultanées sur un vrai PostgreSQL, avec le script sql/V001.
 * Ignoré sans EXCHANGE_TEST_DB_URL, qui doit désigner une base réservée aux tests (voir README.md).
 */
@EnabledIfEnvironmentVariable(named = "EXCHANGE_TEST_DB_URL", matches = ".+")
@SpringBootTest(classes = ExchangeServiceApplication.class, properties = "eureka.client.enabled=false")
public class ExchangeConcurrencyTest {

    private static final int REQUESTS = 8;

    @DynamicPropertySource
    public static void testDatabase(DynamicPropertyRegistry registry) {
        String url = System.getenv("EXCHANGE_TEST_DB_URL");
        if (!url.matches("jdbc:postgresql://[^/]+/\\w*test\\w*(\\?.*)?")) {
            throw new IllegalStateException("Le nom de la base de EXCHANGE_TEST_DB_URL doit contenir « test »");
        }
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("EXCHANGE_TEST_DB_USERNAME", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("EXCHANGE_TEST_DB_PASSWORD", ""));
    }

    @Autowired private ExchangeService service;
    @Autowired private ExchangeRepository repository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactions;
    @MockitoBean private SkillClient skillClient;

    private final String learner = UUID.randomUUID().toString();
    private final String teacher = UUID.randomUUID().toString();
    private final Callable<Exchange> request = this::create;
    private final ExecutorService pool = Executors.newFixedThreadPool(REQUESTS);

    @BeforeEach
    void setUp() {
        jdbc.execute("DROP INDEX IF EXISTS uk_exchange_actif");
        when(skillClient.findOffers(any(), any(), any())).thenReturn(offers());
    }

    @AfterEach
    void tearDown() {
        pool.shutdownNow();
        jdbc.update("DELETE FROM exchanges WHERE requester_keycloak_id = ?", learner);
    }

    @Test
    void onlyOneOfManySimultaneousRequestsIsCreated() throws Exception {
        runScript("V001__index_unique_echange_actif.sql");
        // Toutes les demandes attendent ici, puis cherchent un doublon en même temps
        CyclicBarrier barrier = new CyclicBarrier(REQUESTS);
        when(skillClient.findOffers(any(), any(), any())).thenAnswer(call -> {
            barrier.await(20, TimeUnit.SECONDS);
            return offers();
        });

        List<Throwable> refused = new ArrayList<>();
        for (Future<Exchange> result : pool.invokeAll(Collections.nCopies(REQUESTS, request))) {
            try {
                result.get();
            } catch (ExecutionException e) {
                refused.add(e.getCause());
            }
        }

        assertEquals(REQUESTS - 1, refused.size());
        refused.forEach(this::assertDuplicate);
        assertEquals(1, count());
    }

    /** L'index seul décide : le premier échange n'est pas encore visible quand le second est vérifié. */
    @Test
    void indexRefusesARequestThatPassedTheDuplicateCheck() throws Exception {
        runScript("V001__index_unique_echange_actif.sql");

        Future<Exchange> second = new TransactionTemplate(transactions).execute(status -> {
            insert();
            Future<Exchange> waiting = pool.submit(request);
            awaitBlockedInsert();
            return waiting;
        });

        assertDuplicate(assertThrows(ExecutionException.class,
                () -> second.get(20, TimeUnit.SECONDS)).getCause());
        assertEquals(1, count());
    }

    @Test
    void finishedExchangesDoNotPreventANewRequest() throws Exception {
        runScript("V001__index_unique_echange_actif.sql");

        for (String status : List.of("COMPLETED", "REJECTED", "CANCELLED")) {
            Exchange exchange = create();
            jdbc.update("UPDATE exchanges SET status = ? WHERE id = ?", status, exchange.getId());
        }
        create();
        assertEquals(4, count());
    }

    @Test
    void scriptStopsWithoutTouchingExistingDuplicates() throws Exception {
        insert();
        insert();

        runScript("diagnostic-doublons.sql");
        Exception error = assertThrows(Exception.class,
                () -> runScript("V001__index_unique_echange_actif.sql"));

        assertTrue(error.getMessage().contains("V001 annulee"), error.getMessage());
        assertEquals(2, count());
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM pg_indexes WHERE indexname = 'uk_exchange_actif'", Integer.class));
    }

    private Exchange create() {
        return service.createSecureExchange(learner, teacher, 3L, "Bearer token");
    }

    private void insert() {
        Exchange exchange = new Exchange();
        exchange.setSkillId(3L);
        exchange.assignKeycloakParticipants(learner, teacher);
        repository.saveAndFlush(exchange);
    }

    private void assertDuplicate(Throwable error) {
        assertInstanceOf(IllegalStateException.class, error);
        assertTrue(error.getMessage().contains("existe déjà"), error.getMessage());
    }

    private void awaitBlockedInsert() {
        for (int i = 0; i < 200; i++) {
            Integer blocked = jdbc.queryForObject(
                    "SELECT count(*) FROM pg_locks WHERE NOT granted AND locktype = 'transactionid'", Integer.class);
            if (blocked != null && blocked > 0) return;
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
        fail("La seconde demande n'a pas atteint l'index");
    }

    private SkillOfferPage offers() {
        return new SkillOfferPage(List.of(new SkillOfferPage.SkillOffer(teacher, 3L, "OFFERED", true)));
    }

    private long count() {
        return jdbc.queryForObject(
                "SELECT count(*) FROM exchanges WHERE requester_keycloak_id = ?", Long.class, learner);
    }

    /** Une connexion à part : après une erreur, la transaction du script doit être annulée. */
    private void runScript(String name) throws Exception {
        String sql = Files.readString(Path.of("sql", name));
        try (var connection = jdbc.getDataSource().getConnection(); var statement = connection.createStatement()) {
            try {
                statement.execute(sql);
                while (statement.getMoreResults() || statement.getUpdateCount() != -1) {
                    // Parcourt tous les résultats, pour que chaque erreur remonte
                }
            } catch (Exception e) {
                statement.execute("ROLLBACK");
                throw e;
            }
        }
    }

    @Test
    void historyRemovalIsPersonalAndAppliedBeforePagination() {
        Exchange exchange = create();
        exchange.reject();
        repository.saveAndFlush(exchange);
        service.removeFromHistory(exchange.getId(), teacher);
        service.removeFromHistory(exchange.getId(), teacher);
        assertTrue(service.getMySecureExchanges(teacher).isEmpty());
        assertEquals(0, service.getMyExchangeHistory(teacher, null, null, null, 0, 1).getTotalElements());
        assertEquals(1, service.getMyExchangeHistory(learner, null, null, null, 0, 1).getTotalElements());
        assertEquals(1, service.getMyStatistics(teacher).rejected());
        service.removeFromHistory(exchange.getId(), learner);
        assertTrue(service.getMySecureExchanges(learner).isEmpty());
        assertTrue(repository.existsById(exchange.getId()));
    }
}
