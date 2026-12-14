package tn.esprit.skillswap.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Eureka desactive pendant les tests (pas besoin du serveur 8761). Le config-server (8888) est "optional:" : s'il est eteint, le test demarre avec les valeurs par defaut.
@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
class LearningApiTests {

    private static final String QUIZ = """
            {"skillId":10,"title":"Quiz Java","description":"Bases de Java","passingScore":70}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    // ---------- aides ----------

    private JsonNode json(MvcResult result) throws Exception {
        return mapper.readTree(result.getResponse().getContentAsString());
    }

    private long createQuiz(String owner) throws Exception {
        MvcResult r = mvc.perform(post("/api/quizzes").header("X-User-Id", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(QUIZ))
                .andExpect(status().isCreated())
                .andReturn();
        return json(r).get("id").asLong();
    }

    /** Ajoute une question a 2 options : la premiere est la bonne. Renvoie le JSON de la question. */
    private JsonNode addQuestion(long quizId, String owner, String content) throws Exception {
        String body = """
                {"content":"%s","points":1,"options":[{"label":"Bonne reponse","correct":true},{"label":"Mauvaise reponse","correct":false}]}
                """.formatted(content);
        MvcResult r = mvc.perform(post("/api/quizzes/" + quizId + "/questions").header("X-User-Id", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return json(r);
    }

    private void publish(long quizId, String owner) throws Exception {
        mvc.perform(patch("/api/quizzes/" + quizId + "/publish").header("X-User-Id", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    private String attemptBody(JsonNode question, boolean correct) {
        long optionId = question.get("options").get(correct ? 0 : 1).get("id").asLong();
        return """
                {"answers":[{"questionId":%d,"selectedOptionIds":[%d]}]}
                """.formatted(question.get("id").asLong(), optionId);
    }

    // ---------- scenario principal ----------

    @Test
    void learnerPassesQuizValidatesSkillAndGetsBadge() throws Exception {
        long quizId = createQuiz("teacher_flow");
        JsonNode q1 = addQuestion(quizId, "teacher_flow", "Que signifie JVM ?");
        publish(quizId, "teacher_flow");

        // la vue apprenant ne montre pas les bonnes reponses
        mvc.perform(get("/api/quizzes/" + quizId + "/take"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].options[0].label").exists())
                .andExpect(jsonPath("$.questions[0].options[0].correct").doesNotExist());

        // tentative reussie : 100 % => competence validee + badge GOLD
        mvc.perform(post("/api/quizzes/" + quizId + "/attempts").header("X-User-Id", "learner_flow")
                        .contentType(MediaType.APPLICATION_JSON).content(attemptBody(q1, true)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/attempts/")))
                .andExpect(jsonPath("$.score").value(100))
                .andExpect(jsonPath("$.passed").value(true))
                .andExpect(jsonPath("$.skillValidated").value(true))
                .andExpect(jsonPath("$.badge.code").value("GOLD"));

        mvc.perform(get("/api/progress/me").header("X-User-Id", "learner_flow"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].skillId").value(10))
                .andExpect(jsonPath("$[0].status").value("VALIDATED"))
                .andExpect(jsonPath("$[0].bestScore").value(100))
                .andExpect(jsonPath("$[0].attemptsCount").value(1));

        mvc.perform(get("/api/badges/me").header("X-User-Id", "learner_flow"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].badge.code").value("GOLD"));

        mvc.perform(get("/api/attempts/me").header("X-User-Id", "learner_flow"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void failedAttemptGivesNoBadgeAndKeepsSkillInProgress() throws Exception {
        long quizId = createQuiz("teacher_fail");
        JsonNode q1 = addQuestion(quizId, "teacher_fail", "Que signifie JDK ?");
        publish(quizId, "teacher_fail");

        mvc.perform(post("/api/quizzes/" + quizId + "/attempts").header("X-User-Id", "learner_fail")
                        .contentType(MediaType.APPLICATION_JSON).content(attemptBody(q1, false)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.score").value(0))
                .andExpect(jsonPath("$.passed").value(false))
                .andExpect(jsonPath("$.skillValidated").value(false))
                .andExpect(jsonPath("$.badge").isEmpty());

        mvc.perform(get("/api/progress/me").header("X-User-Id", "learner_fail"))
                .andExpect(jsonPath("$[0].status").value("IN_PROGRESS"));
    }

    @Test
    void attemptsAreLimitedToThreePerQuiz() throws Exception {
        long quizId = createQuiz("teacher_limit");
        JsonNode q1 = addQuestion(quizId, "teacher_limit", "Question limite ?");
        publish(quizId, "teacher_limit");

        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/quizzes/" + quizId + "/attempts").header("X-User-Id", "learner_limit")
                            .contentType(MediaType.APPLICATION_JSON).content(attemptBody(q1, false)))
                    .andExpect(status().isCreated());
        }
        mvc.perform(post("/api/quizzes/" + quizId + "/attempts").header("X-User-Id", "learner_limit")
                        .contentType(MediaType.APPLICATION_JSON).content(attemptBody(q1, true)))
                .andExpect(status().isConflict());
    }

    // ---------- regles et erreurs ----------

    @Test
    void invalidQuizReturns400WithMessagePerField() throws Exception {
        String invalid = """
                {"title":"","passingScore":150}
                """;
        mvc.perform(post("/api/quizzes").header("X-User-Id", "t").contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.skillId").value("La competence est obligatoire"))
                .andExpect(jsonPath("$.errors.title").value("Le titre est obligatoire"))
                .andExpect(jsonPath("$.errors.passingScore").value("Le seuil doit etre compris entre 1 et 100"));
    }

    @Test
    void questionNeedsAtLeastOneCorrectAndOneWrongOption() throws Exception {
        long quizId = createQuiz("teacher_opts");
        String noCorrect = """
                {"content":"Q ?","options":[{"label":"A","correct":false},{"label":"B","correct":false}]}
                """;
        mvc.perform(post("/api/quizzes/" + quizId + "/questions").header("X-User-Id", "teacher_opts")
                        .contentType(MediaType.APPLICATION_JSON).content(noCorrect))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.options").value("Il faut au moins une bonne reponse"));

        String allCorrect = """
                {"content":"Q ?","options":[{"label":"A","correct":true},{"label":"B","correct":true}]}
                """;
        mvc.perform(post("/api/quizzes/" + quizId + "/questions").header("X-User-Id", "teacher_opts")
                        .contentType(MediaType.APPLICATION_JSON).content(allCorrect))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.options").value("Il faut au moins une mauvaise reponse"));
    }

    @Test
    void unknownQuizReturns404() throws Exception {
        mvc.perform(get("/api/quizzes/999999/take")).andExpect(status().isNotFound());
    }

    @Test
    void missingUserHeaderReturns401() throws Exception {
        mvc.perform(post("/api/quizzes").contentType(MediaType.APPLICATION_JSON).content(QUIZ))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void onlyOwnerOrAdminCanEditAQuiz() throws Exception {
        long quizId = createQuiz("owner_user");
        mvc.perform(put("/api/quizzes/" + quizId).header("X-User-Id", "someone_else")
                        .contentType(MediaType.APPLICATION_JSON).content(QUIZ))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/quizzes/" + quizId).header("X-User-Id", "an_admin").header("X-User-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON).content(QUIZ))
                .andExpect(status().isOk());
    }

    @Test
    void cannotPublishEmptyQuizNorEditPublishedQuiz() throws Exception {
        long quizId = createQuiz("owner_pub");
        mvc.perform(patch("/api/quizzes/" + quizId + "/publish").header("X-User-Id", "owner_pub"))
                .andExpect(status().isConflict());

        addQuestion(quizId, "owner_pub", "Une question");
        publish(quizId, "owner_pub");

        mvc.perform(put("/api/quizzes/" + quizId).header("X-User-Id", "owner_pub")
                        .contentType(MediaType.APPLICATION_JSON).content(QUIZ))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/quizzes/" + quizId + "/publish").header("X-User-Id", "owner_pub"))
                .andExpect(status().isConflict());
    }

    @Test
    void draftQuizCanBeDeletedButNotOnePassedByALearner() throws Exception {
        long draftId = createQuiz("owner_del");
        mvc.perform(delete("/api/quizzes/" + draftId).header("X-User-Id", "owner_del"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/quizzes/" + draftId).header("X-User-Id", "owner_del"))
                .andExpect(status().isNotFound());

        long usedId = createQuiz("owner_del");
        JsonNode q = addQuestion(usedId, "owner_del", "Question utilisee");
        publish(usedId, "owner_del");
        mvc.perform(post("/api/quizzes/" + usedId + "/attempts").header("X-User-Id", "learner_del")
                        .contentType(MediaType.APPLICATION_JSON).content(attemptBody(q, true)))
                .andExpect(status().isCreated());
        mvc.perform(delete("/api/quizzes/" + usedId).header("X-User-Id", "owner_del"))
                .andExpect(status().isConflict());
    }

    @Test
    void takingADraftQuizIsRefused() throws Exception {
        long quizId = createQuiz("owner_draft");
        mvc.perform(get("/api/quizzes/" + quizId + "/take")).andExpect(status().isConflict());
    }

    @Test
    void searchIsPaginatedAndFilteredBySkill() throws Exception {
        mvc.perform(post("/api/quizzes").header("X-User-Id", "owner_search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillId\":777,\"title\":\"Quiz recherche\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/quizzes?skillId=777&page=0&size=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].skillId").value(777))
                .andExpect(jsonPath("$.content[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.size").value(5));
        mvc.perform(get("/api/quizzes?size=0")).andExpect(status().isBadRequest());
    }

    @Test
    void badgeIsReadById() throws Exception {
        MvcResult list = mvc.perform(get("/api/badges")).andExpect(status().isOk()).andReturn();
        long goldId = 0;
        for (JsonNode b : json(list)) {
            if ("GOLD".equals(b.get("code").asText())) {
                goldId = b.get("id").asLong();
            }
        }
        mvc.perform(get("/api/badges/" + goldId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("GOLD"))
                .andExpect(jsonPath("$.minScore").value(95));
        mvc.perform(get("/api/badges/999999")).andExpect(status().isNotFound());
    }

    @Test
    void badgesAreSeededAndOnlyAdminCanCreateOne() throws Exception {
        mvc.perform(get("/api/badges"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'BRONZE')]").exists())
                .andExpect(jsonPath("$[?(@.code == 'GOLD')]").exists());

        // seuil 1 : ce badge ne sera jamais "le plus eleve atteint" pour un score reussi (>= 70),
        // donc il ne perturbe pas les autres tests qui attendent le badge GOLD.
        String badge = """
                {"code":"STARTER","name":"Debutant","description":"Premiers pas","minScore":1}
                """;
        mvc.perform(post("/api/badges").header("X-User-Id", "simple_user")
                        .contentType(MediaType.APPLICATION_JSON).content(badge))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/badges").header("X-User-Id", "admin_user").header("X-User-Roles", "USER,ADMIN")
                        .contentType(MediaType.APPLICATION_JSON).content(badge))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/badges").header("X-User-Id", "admin_user").header("X-User-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON).content(badge))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.code").value("Un badge avec ce code existe deja"));
    }
}
