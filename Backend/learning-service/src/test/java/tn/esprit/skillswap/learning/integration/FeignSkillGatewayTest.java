package tn.esprit.skillswap.learning.integration;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/** Mode integration (learning.skill.verify=true) : seul le client HTTP vers skill-service est simule. */
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "learning.skill.verify=true",
        "spring.datasource.url=jdbc:h2:mem:learning-skill-feign;DB_CLOSE_DELAY=-1"
})
class FeignSkillGatewayTest {

    @Autowired
    private SkillGateway gateway;

    @MockBean
    private SkillClient client;

    @Test
    void nameComesFromSkillService() {
        when(client.getById(4L)).thenReturn(new SkillClient.SkillView("Docker"));

        assertThat(gateway).isInstanceOf(FeignSkillGateway.class);
        assertThat(gateway.exists(4L)).isTrue();
        assertThat(gateway.name(4L)).isEqualTo("Docker");
    }

    @Test
    void unknownSkillIsRefused() {
        Request request = Request.create(Request.HttpMethod.GET, "/api/skills/99", Map.of(), null,
                StandardCharsets.UTF_8, null);
        when(client.getById(99L)).thenThrow(FeignException.errorStatus("SkillClient#getById",
                feign.Response.builder().status(404).reason("error").request(request).headers(Map.of()).build()));

        assertThat(gateway.exists(99L)).isFalse();
    }

    @Test
    void skillServiceDownDoesNotBlockLearning() {
        when(client.getById(5L)).thenThrow(new RuntimeException("connection refused"));

        assertThat(gateway.exists(5L)).isTrue();
        assertThat(gateway.name(5L)).isEqualTo("Competence 5");
    }
}
