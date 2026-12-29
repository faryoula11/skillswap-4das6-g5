package com.skillswap.forumservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import com.skillswap.forumservice.client.ExchangeClient;
import com.skillswap.forumservice.client.SkillClient;
import com.skillswap.forumservice.dto.ExchangeDto;
import com.skillswap.forumservice.dto.SkillDto;
import com.skillswap.forumservice.repository.AnswerRepository;
import com.skillswap.forumservice.service.ExpertService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests de bout en bout de l'API du forum, avec une base H2 en mémoire.
 * skill-service, exchange-service et RabbitMQ sont simulés (mocks) : aucun autre service n'est nécessaire.
 * Le membre connecté est simulé avec un JWT de test (spring-security-test) : sub + rôles.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:forumtest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.cloud.config.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "spring.rabbitmq.listener.simple.auto-startup=false"
})
@AutoConfigureMockMvc
class ForumApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private ExpertService expertService;

    @Autowired
    private AnswerRepository answerRepository;

    @Autowired
    private MeterRegistry meterRegistry;

    @MockBean
    private SkillClient skillClient;

    @MockBean
    private ExchangeClient exchangeClient;

    @MockBean
    private RabbitTemplate rabbitTemplate;

    /** Simule un JWT Keycloak : sub = id, rôles = USER par défaut. */
    private static RequestPostProcessor as(String id, String... roles) {
        String[] r = roles.length == 0 ? new String[]{"USER"} : roles;
        GrantedAuthority[] authorities = new GrantedAuthority[r.length];
        for (int i = 0; i < r.length; i++) {
            authorities[i] = new SimpleGrantedAuthority("ROLE_" + r[i]);
        }
        return jwt().jwt(j -> j.subject(id)).authorities(authorities);
    }

    @BeforeEach
    void skillExists() {
        when(skillClient.getSkill(anyLong())).thenReturn(new SkillDto(4L, "Python"));
    }

    private long createTopic(String author) throws Exception {
        MvcResult res = mvc.perform(post("/api/forum/topics")
                        .with(as(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Comment débuter en Python ?","content":"Quelles ressources pour commencer ?","skillId":4}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private long addAnswer(long topicId, String author) throws Exception {
        MvcResult res = mvc.perform(post("/api/forum/topics/" + topicId + "/answers")
                        .with(as(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Commence par le tutoriel officiel.\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = json.readTree(res.getResponse().getContentAsString());
        return node.get("id").asLong();
    }

    @Test
    void createTopicVerifiesSkillAndPublishesEvent() throws Exception {
        createTopic("alice");
        verify(skillClient).getSkill(4L);
        verify(rabbitTemplate, atLeastOnce()).convertAndSend(eq("skillswap.events"), eq("forum.topic.created"), any(Object.class));
    }

    @Test
    void missingTokenGives401() throws Exception {
        mvc.perform(post("/api/forum/topics")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Titre valide\",\"content\":\"Contenu assez long\",\"skillId\":4}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidBodyGives400() throws Exception {
        mvc.perform(post("/api/forum/topics")
                        .with(as("alice"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"content\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists());
    }

    @Test
    void onlyAuthorCanEditTopic() throws Exception {
        long topicId = createTopic("alice");
        mvc.perform(put("/api/forum/topics/" + topicId)
                        .with(as("bob"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Nouveau titre\",\"content\":\"Nouveau contenu du sujet\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void acceptVoteAndCloseRules() throws Exception {
        long topicId = createTopic("alice");
        long answerId = addAnswer(topicId, "bob");

        // Seul l'auteur du sujet choisit la meilleure réponse
        mvc.perform(patch("/api/forum/answers/" + answerId + "/accept").with(as("carol")))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/forum/answers/" + answerId + "/accept").with(as("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true));
        mvc.perform(patch("/api/forum/answers/" + answerId + "/accept").with(as("alice")))
                .andExpect(status().isConflict());

        // On ne vote pas pour soi ; un seul vote par membre (le second remplace le premier)
        mvc.perform(put("/api/forum/answers/" + answerId + "/vote").with(as("bob"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\":1}"))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/forum/answers/" + answerId + "/vote").with(as("carol"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\":1}"))
                .andExpect(jsonPath("$.score").value(1));
        mvc.perform(put("/api/forum/answers/" + answerId + "/vote").with(as("carol"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"value\":-1}"))
                .andExpect(jsonPath("$.score").value(-1));

        // Sujet fermé : plus de réponses
        mvc.perform(patch("/api/forum/topics/" + topicId + "/close").with(as("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
        mvc.perform(post("/api/forum/topics/" + topicId + "/answers").with(as("dave"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Trop tard ?\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void reportOnceAndAdminRemovesContent() throws Exception {
        long topicId = createTopic("alice");
        long answerId = addAnswer(topicId, "bob");
        String body = "{\"targetType\":\"ANSWER\",\"targetId\":" + answerId + ",\"reason\":\"Contenu hors sujet\"}";

        MvcResult res = mvc.perform(post("/api/forum/reports").with(as("carol"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.topicId").value(topicId))
                .andReturn();
        long reportId = json.readTree(res.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/forum/reports").with(as("carol"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/forum/admin/reports").with(as("carol")))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/forum/admin/reports").param("status", "PENDING").with(as("admin", "USER", "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].reason").value("Contenu hors sujet"))
                .andExpect(jsonPath("$.content[0].topicId").value(topicId));

        mvc.perform(patch("/api/forum/admin/reports/" + reportId)
                        .with(as("admin", "USER", "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accepted\":true,\"removeContent\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        assertThat(answerRepository.findById(answerId)).isEmpty();
        mvc.perform(get("/api/forum/topics/" + topicId)).andExpect(jsonPath("$.answerCount").value(0));
    }

    @Test
    void topicLinkedToExchangeIsCheckedWithExchangeService() throws Exception {
        // Échange 12 entre alice et bob, sur la compétence 4
        when(exchangeClient.getExchange(12L))
                .thenReturn(new ExchangeDto(12L, 4L, "COMPLETED", "alice", "bob"));
        String body = """
                {"title":"Question sur ma séance","content":"Je n'ai pas compris les boucles.","skillId":4,"exchangeId":12}
                """;

        // alice participe : 201, et le sujet garde l'exchangeId
        mvc.perform(post("/api/forum/topics").with(as("alice"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.exchangeId").value(12));
        verify(exchangeClient).getExchange(12L);

        // carol ne participe pas : 403
        mvc.perform(post("/api/forum/topics").with(as("carol"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        // l'échange porte sur la compétence 4, pas 7 : 409
        mvc.perform(post("/api/forum/topics").with(as("alice"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("\"skillId\":4", "\"skillId\":7")))
                .andExpect(status().isConflict());
    }

    @Test
    void userSkillEventsMarkExpertAnswers() throws Exception {
        long topicId = createTopic("alice");     // sujet sur la compétence 4
        addAnswer(topicId, "bob");

        // skill-service annonce : bob OFFRE la compétence 4 (message rejoué 2 fois : sans effet)
        expertService.handleUserSkillEvent("evt-1", "userskill.created", "bob", 4L, "OFFERED");
        expertService.handleUserSkillEvent("evt-1", "userskill.created", "bob", 4L, "OFFERED");
        // une compétence seulement RECHERCHÉE ne rend pas expert
        expertService.handleUserSkillEvent("evt-2", "userskill.created", "carol", 4L, "WANTED");
        assertThat(expertService.isExpert("bob", 4L)).isTrue();
        assertThat(expertService.isExpert("carol", 4L)).isFalse();

        mvc.perform(get("/api/forum/topics/" + topicId + "/answers").with(as("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].expert").value(true));

        // bob retire la compétence : plus expert
        expertService.handleUserSkillEvent("evt-3", "userskill.deleted", "bob", 4L, "OFFERED");
        mvc.perform(get("/api/forum/topics/" + topicId + "/answers").with(as("alice")))
                .andExpect(jsonPath("$.content[0].expert").value(false));
    }

    @Test
    void feedFiltersPreviewAndStats() throws Exception {
        // Deux sujets d'alice sur la compétence 77 (isolée des autres tests)
        String body = "{\"title\":\"Question fil %s\",\"content\":\"Contenu de la question %s\",\"skillId\":77}";
        long first = json.readTree(mvc.perform(post("/api/forum/topics").with(as("alice"))
                        .contentType(MediaType.APPLICATION_JSON).content(body.formatted("un", "un")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.authorName").value("alice"))
                .andExpect(jsonPath("$.skillName").value("Python"))
                .andReturn().getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post("/api/forum/topics").with(as("alice"))
                        .contentType(MediaType.APPLICATION_JSON).content(body.formatted("deux", "deux")))
                .andExpect(status().isCreated());

        // bob répond au premier, alice choisit sa réponse : le premier devient "résolu"
        long answerId = addAnswer(first, "bob");
        mvc.perform(patch("/api/forum/answers/" + answerId + "/accept").with(as("alice"))).andExpect(status().isOk());

        mvc.perform(get("/api/forum/topics").param("skillId", "77").param("view", "UNANSWERED"))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/forum/topics").param("skillId", "77").param("view", "RESOLVED"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].acceptedAnswer.authorName").value("bob"))
                .andExpect(jsonPath("$.content[0].acceptedAnswer.accepted").value(true));
        mvc.perform(get("/api/forum/topics").param("skillId", "77").param("sort", "ANSWERS"))
                .andExpect(jsonPath("$.content[0].id").value(first));

        // Vues personnelles
        mvc.perform(get("/api/forum/topics").param("skillId", "77").param("author", "ME").with(as("alice")))
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/forum/topics").param("skillId", "77").param("author", "ANSWERED_BY_ME").with(as("bob")))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/forum/topics").param("author", "ME"))
                .andExpect(status().isUnauthorized());

        // Statistiques publiques
        mvc.perform(get("/api/forum/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTopics").isNumber())
                .andExpect(jsonPath("$.skills").isArray())
                .andExpect(jsonPath("$.experts[?(@.userId == 'bob')].acceptedAnswers").exists());
    }

    @Test
    void searchFindsByKeyword() throws Exception {
        createTopic("alice");
        mvc.perform(get("/api/forum/topics").param("q", "python"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").isNumber());
        mvc.perform(get("/api/forum/topics/999999")).andExpect(status().isNotFound());
    }

    @Test
    void authorNameFollowsLatestKeycloakName() throws Exception {
        MvcResult res = mvc.perform(post("/api/forum/topics")
                        .with(jwt().jwt(j -> j.subject("nina").claim("name", "Ancien Nom"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Nom qui change","content":"Le nom doit suivre le profil.","skillId":4}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.authorName").value("Ancien Nom"))
                .andReturn();
        long id = json.readTree(res.getResponse().getContentAsString()).get("id").asLong();

        // Le même membre revient avec un autre nom : tous ses posts prennent le nouveau nom.
        mvc.perform(get("/api/forum/topics/" + id)
                        .with(jwt().jwt(j -> j.subject("nina").claim("name", "Nouveau Nom"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorName").value("Nouveau Nom"));

        // Un visiteur anonyme voit aussi le nom à jour.
        mvc.perform(get("/api/forum/topics/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authorName").value("Nouveau Nom"));
    }

    @Test
    void businessMetricsAreExposedForMonitoring() throws Exception {
        double topicsBefore = meterRegistry.get("forum.topics.created").counter().count();
        double answersBefore = meterRegistry.get("forum.answers.created").counter().count();

        long topicId = createTopic("metrics-author");
        addAnswer(topicId, "metrics-helper");

        assertThat(meterRegistry.get("forum.topics.created").counter().count()).isEqualTo(topicsBefore + 1);
        assertThat(meterRegistry.get("forum.answers.created").counter().count()).isEqualTo(answersBefore + 1);
        assertThat(meterRegistry.get("forum.topics.unanswered").gauge().value()).isGreaterThanOrEqualTo(0);
        assertThat(meterRegistry.get("forum.reports.pending").gauge().value()).isGreaterThanOrEqualTo(0);
    }

    @Test
    void tooShortAnswerIsRejectedByConfigRule() throws Exception {
        long topicId = createTopic("rules-author");
        mvc.perform(post("/api/forum/topics/" + topicId + "/answers")
                        .with(as("rules-helper"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Oui !\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Une réponse doit contenir au moins 10 caractères."));

        mvc.perform(get("/api/forum/rules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minAnswerLength").value(10));
    }

    @Test
    void swaggerDocumentsErrorCodes() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/forum/topics'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/forum/topics'].post.responses['401']").exists())
                .andExpect(jsonPath("$.paths['/api/forum/topics'].post.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/forum/topics'].post.responses['503']").exists())
                .andExpect(jsonPath("$.paths['/api/forum/admin/reports'].get.responses['403']").exists());
    }
}
