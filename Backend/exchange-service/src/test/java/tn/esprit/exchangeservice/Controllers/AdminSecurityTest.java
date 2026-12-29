package tn.esprit.exchangeservice.Controllers;

import jakarta.servlet.Filter;
import org.springframework.cloud.context.refresh.ContextRefresher;
import tn.esprit.exchangeservice.config.WelcomeMessage;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tn.esprit.exchangeservice.Repositories.ExchangeRepository;
import tn.esprit.exchangeservice.Services.ExchangeService;
import tn.esprit.exchangeservice.config.SecurityConfig;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.*;
import java.util.Optional;
import tn.esprit.exchangeservice.Entities.Exchange;
import tn.esprit.exchangeservice.Exceptions.GlobalExceptionHandler;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(AdminSecurityTest.Config.class)
class AdminSecurityTest {
    private static final String URL = "/api/exchanges/admin/statistics";

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfig.class, ExchangeController.class, ExchangeConfigController.class, GlobalExceptionHandler.class})
    static class Config {
        @Bean ExchangeRepository repository() { return mock(ExchangeRepository.class); }
        @Bean ContextRefresher refresher() { return mock(ContextRefresher.class); }
        @Bean WelcomeMessage welcomeMessage() { return mock(WelcomeMessage.class); }
        @Bean JwtDecoder decoder() { return mock(JwtDecoder.class); }
        @Bean ExchangeService service(ExchangeRepository repository) {
            return new ExchangeService(repository, null, null, null, null, BigDecimal.ONE);
        }
    }

    @Autowired WebApplicationContext context;
    @Autowired ExchangeRepository repository;
    @Autowired JwtDecoder decoder;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        reset(repository, decoder);
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    private void token(String role) {
        when(decoder.decode("test")).thenReturn(Jwt.withTokenValue("test")
                .header("alg", "RS256").subject("participant")
                .claim("realm_access", Map.of("roles", List.of(role))).build());
    }

    @Test
    void missingToken() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    @Test
    void userCannotReadGlobalCounts() throws Exception {
        token("USER");
        mvc.perform(get(URL).header("Authorization", "Bearer test"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(repository);
    }

    @Test
    void adminGetsCountsWithZerosForMissingStatuses() throws Exception {
        token("ADMIN");
        var row = mock(ExchangeRepository.StatusCount.class);
        when(row.getStatus()).thenReturn(ExchangeStatus.COMPLETED);
        when(row.getAmount()).thenReturn(3L);
        when(repository.countByExchangeStatus()).thenReturn(List.of(row));
        mvc.perform(get(URL).header("Authorization", "Bearer test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.COMPLETED").value(3))
                .andExpect(jsonPath("$.PENDING").value(0));
    }

    @Test
    void unauthenticatedDeleteIsRejected() throws Exception {
        mvc.perform(delete("/api/exchanges/42")).andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    @Test
    void removalChecksOwnerAndStateAndIsIdempotent() throws Exception {
        token("USER");
        var url = "/api/exchanges/42";
        mvc.perform(delete(url).header("Authorization", "Bearer test")).andExpect(status().isNotFound());
        Exchange other = new Exchange();
        other.assignKeycloakParticipants("someone", "teacher");
        other.reject();
        Exchange mine = new Exchange();
        mine.assignKeycloakParticipants("participant", "teacher");
        when(repository.findWithLockById(42L)).thenReturn(Optional.of(other)).thenReturn(Optional.of(mine));
        mvc.perform(delete(url).header("Authorization", "Bearer test")).andExpect(status().isForbidden());
        mvc.perform(delete(url).header("Authorization", "Bearer test")).andExpect(status().isConflict());
        mine.accept();
        mvc.perform(delete(url).header("Authorization", "Bearer test")).andExpect(status().isConflict());
        mine.complete();
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(delete(url).header("Authorization", "Bearer test"))
                    .andExpect(status().isNoContent()).andExpect(content().string(""));
        }
        verify(repository, never()).delete(any(Exchange.class));
    }

    @Test
    void configRefreshRequiresAdminAndWelcomeRequiresLogin() throws Exception {
        var refresher = context.getBean(ContextRefresher.class);
        var message = context.getBean(WelcomeMessage.class);
        when(message.text()).thenReturn("Exchange");
        String read = "/api/exchanges/welcome";
        String refresh = "/api/exchanges/admin/refresh";
        mvc.perform(get(read)).andExpect(status().isUnauthorized());
        mvc.perform(post(refresh)).andExpect(status().isUnauthorized());
        mvc.perform(post("/actuator/refresh")).andExpect(status().isUnauthorized());
        token("USER");
        mvc.perform(get(read).header("Authorization", "Bearer test"))
                .andExpect(status().isOk()).andExpect(content().string("Exchange"));
        mvc.perform(post(refresh).header("Authorization", "Bearer test")).andExpect(status().isForbidden());
        mvc.perform(post("/actuator/refresh").header("Authorization", "Bearer test"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(refresher);
        token("ADMIN");
        mvc.perform(post(refresh).header("Authorization", "Bearer test"))
                .andExpect(status().isOk()).andExpect(content().string("Exchange"));
        verify(refresher).refresh();
    }
}
