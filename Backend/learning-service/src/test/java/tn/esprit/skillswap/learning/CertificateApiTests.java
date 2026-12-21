package tn.esprit.skillswap.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tn.esprit.skillswap.learning.integration.ExchangeGateway;
import tn.esprit.skillswap.learning.integration.ReviewGateway;
import tn.esprit.skillswap.learning.messaging.UserSkillDeletedListener;
import tn.esprit.skillswap.learning.messaging.UserSkillEvent;
import tn.esprit.skillswap.learning.service.CertificateService;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Certificats : les appels vers exchange-service et review-service sont simules (MockBean),
 * ce qui permet de tester aussi les refus (echange non termine, pas d'avis).
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
class CertificateApiTests {

    /** Chaque test travaille sur sa propre competence (la base H2 est partagee entre les tests). */
    private static final AtomicLong NEXT_SKILL = new AtomicLong(500);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private CertificateService certificateService;

    @MockBean
    private ExchangeGateway exchangeGateway;

    @MockBean
    private ReviewGateway reviewGateway;

    @BeforeEach
    void otherServicesAgreeByDefault() {
        when(exchangeGateway.isCompletedParticipant(anyLong(), anyString(), anyLong())).thenReturn(true);
        when(reviewGateway.hasReviewed(anyLong(), anyString())).thenReturn(true);
    }

    // ---------- aides ----------

    private JsonNode json(MvcResult result) throws Exception {
        return mapper.readTree(result.getResponse().getContentAsString());
    }

    /** Quiz publie d'une question (la 1re option est la bonne). Renvoie [skillId, quizId, questionId, bonne, mauvaise]. */
    private long[] publishedQuiz() throws Exception {
        long skillId = NEXT_SKILL.incrementAndGet();
        MvcResult quiz = mvc.perform(post("/api/quizzes").header("X-User-Id", "teacher_cert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillId\":%d,\"title\":\"Quiz certif\",\"passingScore\":70}".formatted(skillId)))
                .andExpect(status().isCreated()).andReturn();
        long quizId = json(quiz).get("id").asLong();
        MvcResult question = mvc.perform(post("/api/quizzes/" + quizId + "/questions").header("X-User-Id", "teacher_cert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":"Que signifie JVM ?","points":1,"options":[{"label":"Java Virtual Machine","correct":true},{"label":"Java Visual Mode","correct":false}]}
                                """))
                .andExpect(status().isCreated()).andReturn();
        JsonNode q = json(question);
        mvc.perform(patch("/api/quizzes/" + quizId + "/publish").header("X-User-Id", "teacher_cert"))
                .andExpect(status().isOk());
        return new long[]{skillId, quizId, q.get("id").asLong(),
                q.get("options").get(0).get("id").asLong(), q.get("options").get(1).get("id").asLong()};
    }

    /** Passe le quiz et renvoie l'id de la tentative. exchangeId peut etre null. */
    private long attempt(long[] quiz, String learner, Long exchangeId, boolean correct) throws Exception {
        String exchange = exchangeId == null ? "" : "\"exchangeId\":" + exchangeId + ",";
        String body = "{%s\"answers\":[{\"questionId\":%d,\"selectedOptionIds\":[%d]}]}"
                .formatted(exchange, quiz[2], correct ? quiz[3] : quiz[4]);
        MvcResult r = mvc.perform(post("/api/quizzes/" + quiz[1] + "/attempts").header("X-User-Id", learner)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return json(r).get("attemptId").asLong();
    }

    private MvcResult requestCertificate(String learner, long attemptId, int expectedStatus) throws Exception {
        return mvc.perform(post("/api/certificates").header("X-User-Id", learner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"attemptId\":" + attemptId + "}"))
                .andExpect(status().is(expectedStatus)).andReturn();
    }

    // ---------- delivrance ----------

    @Test
    void passedAttemptAfterCompletedExchangeGivesACertificateThatAnyoneCanVerify() throws Exception {
        long[] quiz = publishedQuiz();
        long attemptId = attempt(quiz, "learner_cert", 7L, true);

        MvcResult created = mvc.perform(post("/api/certificates").header("X-User-Id", "learner_cert")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"attemptId\":" + attemptId + "}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/certificates/")))
                .andExpect(jsonPath("$.code").value(matchesPattern("LRN-\\d{4}-[A-Z2-9]{6}")))
                .andExpect(jsonPath("$.skillId").value(quiz[0]))
                .andExpect(jsonPath("$.skillName").value("Competence " + quiz[0]))
                .andExpect(jsonPath("$.exchangeId").value(7))
                .andExpect(jsonPath("$.score").value(100))
                .andExpect(jsonPath("$.badgeCode").value("GOLD"))
                .andExpect(jsonPath("$.status").value("VALID"))
                .andReturn();
        String code = json(created).get("code").asText();

        mvc.perform(get("/api/certificates/me").header("X-User-Id", "learner_cert"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value(code));

        // verification publique : pas d'en-tete X-User-Id, et l'identifiant de l'apprenant n'est pas expose
        mvc.perform(get("/api/certificates/verify/" + code.toLowerCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.badgeCode").value("GOLD"))
                .andExpect(jsonPath("$.learnerId").doesNotExist());
    }

    @Test
    void onlyOneValidCertificatePerSkill() throws Exception {
        long[] quiz = publishedQuiz();
        long first = attempt(quiz, "learner_dup", 8L, true);
        long second = attempt(quiz, "learner_dup", 8L, true);
        requestCertificate("learner_dup", first, 201);
        mvc.perform(post("/api/certificates").header("X-User-Id", "learner_dup")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"attemptId\":" + second + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.skillId").exists());
    }

    @Test
    void failedAttemptGivesNoCertificate() throws Exception {
        long[] quiz = publishedQuiz();
        long attemptId = attempt(quiz, "learner_failcert", 9L, false);
        mvc.perform(post("/api/certificates").header("X-User-Id", "learner_failcert")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"attemptId\":" + attemptId + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("n'est pas reussie")));
    }

    @Test
    void attemptWithoutExchangeGivesNoCertificate() throws Exception {
        long[] quiz = publishedQuiz();
        long attemptId = attempt(quiz, "learner_noexch", null, true);
        requestCertificate("learner_noexch", attemptId, 409);
    }

    @Test
    void cannotUseSomeoneElsesAttempt() throws Exception {
        long[] quiz = publishedQuiz();
        long attemptId = attempt(quiz, "learner_owner", 10L, true);
        requestCertificate("learner_thief", attemptId, 403);
        requestCertificate("learner_owner", 999_999L, 404);
    }

    @Test
    void certificateNeedsAReviewOfTheSession() throws Exception {
        long[] quiz = publishedQuiz();
        long attemptId = attempt(quiz, "learner_noreview", 11L, true);
        when(reviewGateway.hasReviewed(eq(11L), eq("learner_noreview"))).thenReturn(false);

        mvc.perform(post("/api/certificates").header("X-User-Id", "learner_noreview")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"attemptId\":" + attemptId + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("avis")));
    }

    @Test
    void certificateNeedsACompletedExchange() throws Exception {
        long[] quiz = publishedQuiz();
        long attemptId = attempt(quiz, "learner_open", 12L, true);
        // l'echange est encore en cours au moment de la demande de certificat
        when(exchangeGateway.isCompletedParticipant(eq(12L), eq("learner_open"), anyLong())).thenReturn(false);

        mvc.perform(post("/api/certificates").header("X-User-Id", "learner_open")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"attemptId\":" + attemptId + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("echange 12")));
    }

    @Test
    void certificateIsReadByIdByItsOwnerOrAnAdmin() throws Exception {
        long[] quiz = publishedQuiz();
        long attemptId = attempt(quiz, "learner_get", 15L, true);
        MvcResult created = requestCertificate("learner_get", attemptId, 201);
        long id = json(created).get("id").asLong();
        String location = created.getResponse().getHeader("Location");

        // le lien Location renvoye a la creation fonctionne
        mvc.perform(get(location).header("X-User-Id", "learner_get"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("VALID"));
        mvc.perform(get("/api/certificates/" + id).header("X-User-Id", "someone_else"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/certificates/" + id).header("X-User-Id", "admin1").header("X-User-Roles", "ADMIN"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/certificates/999999").header("X-User-Id", "learner_get"))
                .andExpect(status().isNotFound());

        // liste complete : ADMIN seulement
        mvc.perform(get("/api/certificates").header("X-User-Id", "learner_get"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/certificates").header("X-User-Id", "admin1").header("X-User-Roles", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == %d)]".formatted(id)).exists());
    }

    // ---------- revocation ----------

    @Test
    void onlyAdminRevokesAndARevokedCertificateCanBeReplaced() throws Exception {
        long[] quiz = publishedQuiz();
        long attemptId = attempt(quiz, "learner_rev", 13L, true);
        JsonNode cert = json(requestCertificate("learner_rev", attemptId, 201));
        long id = cert.get("id").asLong();
        String code = cert.get("code").asText();
        String reason = "{\"reason\":\"Fraude constatee\"}";

        mvc.perform(patch("/api/certificates/" + id + "/revoke").header("X-User-Id", "learner_rev")
                        .header("X-User-Roles", "USER").contentType(MediaType.APPLICATION_JSON).content(reason))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/certificates/" + id + "/revoke").header("X-User-Id", "admin1")
                        .header("X-User-Roles", "ADMIN").contentType(MediaType.APPLICATION_JSON).content(reason))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"))
                .andExpect(jsonPath("$.revocationReason").value("Fraude constatee"));

        mvc.perform(patch("/api/certificates/" + id + "/revoke").header("X-User-Id", "admin1")
                        .header("X-User-Roles", "ADMIN").contentType(MediaType.APPLICATION_JSON).content(reason))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/certificates/verify/" + code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.status").value("REVOKED"));

        // une fois revoque, l'apprenant peut obtenir un nouveau certificat
        requestCertificate("learner_rev", attemptId, 201);
    }

    @Test
    void unknownCodeReturns404AndRevokeNeedsAReason() throws Exception {
        mvc.perform(get("/api/certificates/verify/LRN-2000-XXXXXX")).andExpect(status().isNotFound());
        mvc.perform(patch("/api/certificates/1/revoke").header("X-User-Id", "admin1").header("X-User-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());
    }

    // ---------- asynchrone : userskill.deleted (skill-service) ----------

    @Test
    void removedSkillRevokesTheCertificateOnlyOnce() throws Exception {
        long[] quiz = publishedQuiz();
        long attemptId = attempt(quiz, "learner_removed", 14L, true);
        String code = json(requestCertificate("learner_removed", attemptId, 201)).get("code").asText();

        UserSkillDeletedListener listener = new UserSkillDeletedListener(certificateService);
        UserSkillEvent event = new UserSkillEvent("evt-1", "userskill.deleted", 3L, "learner_removed", quiz[0],
                "Java", Instant.now());
        listener.onUserSkillDeleted(event);

        mvc.perform(get("/api/certificates/verify/" + code))
                .andExpect(jsonPath("$.valid").value(false));
        // message recu une deuxieme fois : rien a revoquer (idempotent)
        assertThat(certificateService.revokeForRemovedSkill("learner_removed", quiz[0])).isZero();
        // un message incomplet est ignore sans erreur
        listener.onUserSkillDeleted(new UserSkillEvent("evt-2", "userskill.deleted", null, null, null, null, null));
    }

    @Test
    void certificateRoutesNeedTheUserHeaderExceptVerify() throws Exception {
        mvc.perform(get("/api/certificates/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/certificates").contentType(MediaType.APPLICATION_JSON).content("{\"attemptId\":1}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/certificates").header("X-User-Id", "x").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.attemptId").exists());
    }
}
