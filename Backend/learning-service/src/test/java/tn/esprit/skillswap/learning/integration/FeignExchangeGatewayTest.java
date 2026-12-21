package tn.esprit.skillswap.learning.integration;

import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Mode integration (learning.exchange.verify=true) : c'est FeignExchangeGateway qui est injecte,
 * avec le vrai circuit breaker Resilience4j. Seul le client HTTP vers exchange-service est simule.
 */
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "learning.exchange.verify=true",
        "spring.datasource.url=jdbc:h2:mem:learning-feign;DB_CLOSE_DELAY=-1"
})
class FeignExchangeGatewayTest {

    private static final String LEARNER = "learner-sub";
    private static final Long SKILL = 4L;

    @Autowired
    private ExchangeGateway gateway;

    @MockBean
    private ExchangeClient client;

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void feignImplementationIsUsedWhenVerifyIsTrue() {
        assertThat(gateway).isInstanceOf(FeignExchangeGateway.class);
    }

    @Test
    void completedExchangeRequestedByLearnerIsAccepted() {
        when(client.getById(eq(1L), any())).thenReturn(new ExchangeView(1L, "COMPLETED", LEARNER, SKILL));

        assertThat(gateway.isCompletedByLearner(1L, LEARNER, SKILL)).isTrue();
    }

    @Test
    void teacherOfTheExchangeIsRefused() {
        // LEARNER n'a pas demande cet echange : il y etait le formateur (receiver)
        when(client.getById(eq(2L), any())).thenReturn(new ExchangeView(2L, "COMPLETED", "other-learner", SKILL));

        assertThat(gateway.isCompletedByLearner(2L, LEARNER, SKILL)).isFalse();
    }

    @Test
    void exchangeNotCompletedIsRefused() {
        when(client.getById(eq(3L), any())).thenReturn(new ExchangeView(3L, "ACCEPTED", LEARNER, SKILL));

        assertThat(gateway.isCompletedByLearner(3L, LEARNER, SKILL)).isFalse();
    }

    @Test
    void exchangeOnAnotherSkillIsRefused() {
        when(client.getById(eq(9L), any())).thenReturn(new ExchangeView(9L, "COMPLETED", LEARNER, 5L));

        assertThat(gateway.isCompletedByLearner(9L, LEARNER, SKILL)).isFalse();
    }

    @Test
    void userWhoIsNotTheLearnerIsRefused() {
        when(client.getById(eq(4L), any())).thenReturn(new ExchangeView(4L, "COMPLETED", "b", SKILL));

        assertThat(gateway.isCompletedByLearner(4L, LEARNER, SKILL)).isFalse();
    }

    @Test
    void forbiddenOrUnknownExchangeIsRefused() {
        when(client.getById(eq(5L), any())).thenThrow(feignError(403));
        when(client.getById(eq(6L), any())).thenThrow(feignError(404));

        assertThat(gateway.isCompletedByLearner(5L, LEARNER, SKILL)).isFalse();
        assertThat(gateway.isCompletedByLearner(6L, LEARNER, SKILL)).isFalse();
    }

    @Test
    void exchangeServiceDownFallsBackToRefusal() {
        when(client.getById(eq(7L), any())).thenThrow(new RuntimeException("connection refused"));

        assertThat(gateway.isCompletedByLearner(7L, LEARNER, SKILL)).isFalse();
    }

    @Test
    void learnerTokenIsForwardedToExchangeService() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer learner-token");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        when(client.getById(eq(8L), any())).thenReturn(new ExchangeView(8L, "COMPLETED", LEARNER, SKILL));

        assertThat(gateway.isCompletedByLearner(8L, LEARNER, SKILL)).isTrue();
        verify(client).getById(8L, "Bearer learner-token");
    }

    private static FeignException feignError(int status) {
        Request request = Request.create(Request.HttpMethod.GET, "/api/exchanges/x", Map.of(), null,
                StandardCharsets.UTF_8, null);
        return FeignException.errorStatus("ExchangeClient#getById",
                feign.Response.builder().status(status).reason("error").request(request).headers(Map.of()).build());
    }
}
