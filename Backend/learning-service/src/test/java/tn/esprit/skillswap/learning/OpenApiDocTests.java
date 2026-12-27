package tn.esprit.skillswap.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** La documentation OpenAPI reste complete : resume, codes de retour, schemas et securite. */
@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
class OpenApiDocTests {

    private static final Set<String> METHODS = Set.of("get", "post", "put", "patch", "delete");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    private JsonNode doc;

    @BeforeEach
    void loadDoc() throws Exception {
        doc = mapper.readTree(mvc.perform(get("/v3/api-docs")).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode operation(String path, String method) {
        return doc.path("paths").path(path).path(method);
    }

    private Set<String> codes(String path, String method) {
        Set<String> codes = new LinkedHashSet<>();
        operation(path, method).path("responses").fieldNames().forEachRemaining(codes::add);
        return codes;
    }

    @Test
    void everyOperationHasASummaryAndExactlyOneSuccessCode() {
        List<String> incomplete = new ArrayList<>();
        int[] count = {0};
        doc.path("paths").fields().forEachRemaining(path -> path.getValue().fields().forEachRemaining(op -> {
            if (!METHODS.contains(op.getKey())) {
                return;
            }
            count[0]++;
            long success = codes(path.getKey(), op.getKey()).stream().filter(c -> c.startsWith("2")).count();
            if (op.getValue().path("summary").asText().isBlank() || success != 1) {
                incomplete.add(op.getKey() + " " + path.getKey());
            }
        }));
        assertThat(count[0]).isEqualTo(27);
        assertThat(incomplete).isEmpty();
    }

    @Test
    void returnCodesMatchTheApi() {
        assertThat(codes("/api/quizzes", "post")).containsExactly("201", "400", "401");
        assertThat(codes("/api/quizzes/{id}", "delete")).containsExactly("204", "400", "401", "403", "404", "409");
        assertThat(codes("/api/certificates/verify/{code}", "get")).containsExactly("200", "404");
        assertThat(operation("/api/quizzes", "post").at("/responses/201/content").toString())
                .contains("#/components/schemas/QuizResponse");
    }

    @Test
    void errorsUseTheSharedProblemDetailsResponses() {
        String ref = operation("/api/quizzes", "post").at("/responses/400/$ref").asText();
        assertThat(ref).isEqualTo("#/components/responses/BadRequest");
        assertThat(doc.path("components").path("schemas").path("Problem").path("properties").has("detail")).isTrue();
        for (String name : List.of("BadRequest", "Unauthorized", "Forbidden", "NotFound", "Conflict")) {
            assertThat(doc.path("components").path("responses").path(name).path("content")
                    .path("application/problem+json").path("schema").path("$ref").asText())
                    .isEqualTo("#/components/schemas/Problem");
        }
    }

    @Test
    void securityIsDocumentedAndPublicVerificationHasNone() {
        JsonNode bearer = doc.at("/components/securitySchemes/bearer");
        assertThat(bearer.path("scheme").asText()).isEqualTo("bearer");
        assertThat(bearer.path("bearerFormat").asText()).isEqualTo("JWT");
        assertThat(doc.path("security")).hasSize(2);
        JsonNode publicSecurity = operation("/api/certificates/verify/{code}", "get").path("security");
        assertThat(publicSecurity.isArray()).isTrue();
        assertThat(publicSecurity).isEmpty();
    }
}
