package tn.esprit.skillswap.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Les actions des utilisateurs font bouger les metriques lues par Prometheus. */
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:metricsdb",
        "management.endpoints.web.exposure.include=prometheus"})
@AutoConfigureMockMvc
@AutoConfigureObservability(tracing = false)
@DirtiesContext
class LearningMetricsTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    private JsonNode send(MockHttpServletRequestBuilder request, String user, String body) throws Exception {
        return mapper.readTree(mvc.perform(request.header("X-User-Id", user)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString());
    }

    private double metric(String name) throws Exception {
        String text = mvc.perform(get("/actuator/prometheus")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return text.lines().filter(line -> line.startsWith(name + "{") && line.contains("application=\"learning-service\""))
                .mapToDouble(line -> Double.parseDouble(line.substring(line.lastIndexOf(' ') + 1)))
                .sum();
    }

    @Test
    void businessMetricsFollowQuizAttemptsAndCertificates() throws Exception {
        assertThat(metric("learning_attempts_total")).isZero();
        assertThat(metric("learning_quizzes_published")).isZero();

        long quiz = send(post("/api/quizzes"), "teacher",
                "{\"skillId\":10,\"title\":\"Quiz\",\"passingScore\":70}").get("id").asLong();
        send(post("/api/quizzes/" + quiz + "/questions"), "teacher", """
                {"content":"JVM ?","points":1,"options":[{"label":"A","correct":true},{"label":"B","correct":false}]}""");
        JsonNode question = send(patch("/api/quizzes/" + quiz + "/publish"), "teacher", "").get("questions").get(0);
        assertThat(metric("learning_quizzes_published")).isEqualTo(1);

        String body = "{\"exchangeId\":1,\"answers\":[{\"questionId\":%d,\"selectedOptionIds\":[%d]}]}";
        long id = question.get("id").asLong();
        send(post("/api/quizzes/" + quiz + "/attempts"), "learner",
                body.formatted(id, question.get("options").get(1).get("id").asLong()));
        long attempt = send(post("/api/quizzes/" + quiz + "/attempts"), "learner",
                body.formatted(id, question.get("options").get(0).get("id").asLong())).get("attemptId").asLong();
        send(post("/api/certificates"), "learner", "{\"attemptId\":" + attempt + "}");

        assertThat(metric("learning_attempts_total")).isEqualTo(2);
        assertThat(metric("learning_badges_awarded_total")).isEqualTo(1);
        assertThat(metric("learning_certificates_issued_total")).isEqualTo(1);
        assertThat(metric("learning_certificates_valid")).isEqualTo(1);
    }
}
