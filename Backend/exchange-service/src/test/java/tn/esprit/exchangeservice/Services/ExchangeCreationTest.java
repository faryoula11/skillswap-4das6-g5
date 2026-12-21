package tn.esprit.exchangeservice.Services;

import feign.Client;
import feign.Feign;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.cloud.openfeign.support.SpringMvcContract;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tn.esprit.exchangeservice.Controllers.ExchangeController;
import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import tn.esprit.exchangeservice.Exceptions.GlobalExceptionHandler;
import tn.esprit.exchangeservice.Repositories.ExchangeRepository;
import tn.esprit.exchangeservice.Repositories.TrainingSessionRepository;
import tn.esprit.exchangeservice.client.CreditClient;
import tn.esprit.exchangeservice.client.SkillClient;
import tn.esprit.exchangeservice.messaging.ExchangeEventPublisher;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Création d'une demande, avec le vrai client Feign branché sur des réponses simulées. */
class ExchangeCreationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ExchangeRepository repository = mock(ExchangeRepository.class);
    private final Client http = mock(Client.class);
    private final SkillClient skillClient = Feign.builder()
            .contract(new SpringMvcContract())
            .client(http)
            .retryer(feign.Retryer.NEVER_RETRY)
            .decoder((response, type) -> JSON.readValue(
                    response.body().asInputStream(), JSON.constructType(type)))
            .target(SkillClient.class, "http://skill-service");
    private final ExchangeService service = new ExchangeService(
            repository, mock(TrainingSessionRepository.class), skillClient,
            mock(ExchangeEventPublisher.class), mock(CreditClient.class), new BigDecimal("1.00"));

    private Request sent;

    @BeforeEach
    void setUp() throws IOException {
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        skillServiceAnswers(200, offer("teacher", 3, "OFFERED", true));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createsWhenTeacherOffersTheSkill() throws Exception {
        create().andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.skillId").value(3))
                .andExpect(jsonPath("$.requesterKeycloakId").value("learner"))
                .andExpect(jsonPath("$.receiverKeycloakId").value("teacher"));

        verify(repository).save(any());
    }

    @Test
    void forwardsJwtAndFiltersToSkillService() throws Exception {
        create();

        URI uri = URI.create(sent.url());
        assertEquals("/api/user-skills", uri.getPath());
        assertEquals(List.of("skillId=3", "type=OFFERED", "userId=teacher"),
                List.of(uri.getQuery().split("&")).stream().sorted().toList());
        assertEquals(List.of("Bearer token"), List.copyOf(sent.headers().get("Authorization")));
    }

    @ParameterizedTest
    @CsvSource({
            "teacher, 3, OFFERED, false",
            "teacher, 3, WANTED,  true",
            "other,   3, OFFERED, true",
            "teacher, 4, OFFERED, true"
    })
    void refusesWhenNoOfferMatches(String user, long skill, String type, boolean active) throws Exception {
        skillServiceAnswers(200, offer(user, skill, type, active));
        assertRefused(400);
    }

    @Test
    void refusesWhenTeacherHasNoOffer() throws Exception {
        skillServiceAnswers(200, "");
        assertRefused(400).andExpect(jsonPath("$.error")
                .value("Ce formateur ne propose pas cette compétence actuellement"));
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 404, 500, 503})
    void refusesWhenOfferCannotBeVerified(int skillStatus) throws Exception {
        skillServiceAnswers(skillStatus, "");
        assertRefused(503);
    }

    @Test
    void refusesWhenSkillServiceIsUnreachable() throws Exception {
        reset(http);
        when(http.execute(any(), any())).thenThrow(new IOException("connexion refusée"));
        assertRefused(503);
    }

    @Test
    void refusesDuplicateOfPendingOrAcceptedExchange() throws Exception {
        when(repository.existsByRequesterKeycloakIdAndReceiverKeycloakIdAndSkillIdAndStatusIn(
                "learner", "teacher", 3L,
                List.of(ExchangeStatus.PENDING, ExchangeStatus.ACCEPTED))).thenReturn(true);

        assertRefused(409).andExpect(jsonPath("$.error").value(
                "Un échange en attente ou accepté existe déjà avec ce formateur pour cette compétence"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ERROR: duplicate key value violates unique constraint \"uk_exchange_actif\"",
            "ERREUR: la valeur d'une clé dupliquée rompt la contrainte unique « uk_exchange_actif »"
    })
    void answers409WhenActiveExchangeIndexIsViolated(String message) throws Exception {
        saveFails(message, "23505");
        create().andExpect(status().isConflict()).andExpect(jsonPath("$.error").value(
                "Un échange en attente ou accepté existe déjà avec ce formateur pour cette compétence"));
    }

    @ParameterizedTest
    @CsvSource({
            "ERROR: violates unique constraint \"exchanges_pkey\", 23505",
            "ERROR: uk_exchange_actif mentionné par une autre erreur, 23502"
    })
    void otherDatabaseErrorsAreNotReportedAsDuplicates(String message, String sqlState) {
        saveFails(message, sqlState);
        assertThrows(DataIntegrityViolationException.class,
                () -> service.createSecureExchange("learner", "teacher", 3L, "Bearer token"));
    }

    private void saveFails(String message, String sqlState) {
        reset(repository);
        when(repository.save(any())).thenThrow(new DataIntegrityViolationException(
                "échec", new RuntimeException(new SQLException(message, sqlState))));
    }

    /** COMPLETED, REJECTED et CANCELLED ne font pas partie des statuts recherchés. */
    @Test
    void onlyPendingAndAcceptedBlockANewRequest() throws Exception {
        create().andExpect(status().isCreated());

        verify(repository).existsByRequesterKeycloakIdAndReceiverKeycloakIdAndSkillIdAndStatusIn(
                "learner", "teacher", 3L,
                List.of(ExchangeStatus.PENDING, ExchangeStatus.ACCEPTED));
        verify(repository, never()).delete(any(Exchange.class));
    }

    @Test
    void invalidRequestsDoNotReachSkillService() {
        assertThrows(IllegalArgumentException.class,
                () -> service.createSecureExchange("learner", "learner", 3L, "Bearer token"));
        assertThrows(IllegalArgumentException.class,
                () -> service.createSecureExchange("learner", " ", 3L, "Bearer token"));
        assertThrows(IllegalArgumentException.class,
                () -> service.createSecureExchange("learner", "teacher", null, "Bearer token"));
        verifyNoInteractions(http, repository);
    }

    private ResultActions assertRefused(int expected) throws Exception {
        ResultActions result = create().andExpect(status().is(expected));
        verify(repository, never()).save(any());
        return result;
    }

    private ResultActions create() throws Exception {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject("learner").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new ExchangeController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        return mvc.perform(post("/api/exchanges").contentType(MediaType.APPLICATION_JSON)
                .content("{\"receiverKeycloakId\":\"teacher\",\"skillId\":3}"));
    }

    private static String offer(String user, long skill, String type, boolean active) {
        return """
                {"id":10,"userId":"%s","skillId":%d,"skillName":"Java","categoryName":"Dev","type":"%s",
                 "level":"EXPERT","description":null,"active":%b,"createdAt":"2026-11-15T22:00:00Z",
                 "endorsementCount":0,"mentorBadge":"NOUVEAU"}""".formatted(user, skill, type, active);
    }

    private void skillServiceAnswers(int status, String offers) throws IOException {
        String body = "{\"content\":[" + offers + "],\"page\":0,\"size\":10,\"totalElements\":1,\"totalPages\":1,\"last\":true}";
        reset(http);
        when(http.execute(any(), any())).thenAnswer(call -> {
            sent = call.getArgument(0);
            return Response.builder().request(sent).status(status).headers(Map.of())
                    .body(body, StandardCharsets.UTF_8).build();
        });
    }
}
