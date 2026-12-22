package tn.esprit.exchangeservice.Controllers;

import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tn.esprit.exchangeservice.Entities.Participant;
import tn.esprit.exchangeservice.Repositories.ParticipantRepository;
import tn.esprit.exchangeservice.Services.ParticipantService;
import tn.esprit.exchangeservice.config.ParticipantConfig;
import tn.esprit.exchangeservice.config.SecurityConfig;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Endpoint des partenaires derrière la vraie configuration de sécurité ; seul le décodage du JWT est simulé. */
@SpringJUnitWebConfig(PartnerSecurityTest.Config.class)
class PartnerSecurityTest {

    private static final Instant ISSUED_AT = Instant.parse("2026-12-20T10:00:00Z");
    private static final String URL = "/api/exchanges/partners";

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfig.class, ParticipantConfig.class, ParticipantService.class, PartnerController.class})
    static class Config {
        @Bean
        ParticipantRepository participantRepository() {
            return mock(ParticipantRepository.class);
        }

        @Bean
        JwtDecoder jwtDecoder() {
            return mock(JwtDecoder.class);
        }
    }

    @Autowired private WebApplicationContext context;
    @Autowired private ParticipantRepository repository;
    @Autowired private JwtDecoder decoder;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(repository, decoder);
        when(decoder.decode("learner-token")).thenReturn(Jwt.withTokenValue("learner-token")
                .header("alg", "none").subject("learner").issuedAt(ISSUED_AT).expiresAt(ISSUED_AT.plusSeconds(60))
                .claim("given_name", "Lina").claim("family_name", "Ben Ali").claim("email", "lina@example.com")
                .build());
        when(decoder.decode("forged")).thenThrow(new BadJwtException("signature invalide"));
        when(repository.findPartnersOf("learner")).thenReturn(
                List.of(new Participant("teacher", "Sami", "Trabelsi", ISSUED_AT)));
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    @Test
    void requiresAValidToken() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(get(URL).header("Authorization", "Bearer forged")).andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    @Test
    void identityComesFromTheTokenOnly() throws Exception {
        mvc.perform(get(URL).header("Authorization", "Bearer learner-token")
                        .param("userId", "victim").param("keycloakId", "victim").header("X-User-Id", "victim"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [{"keycloakId": "teacher", "firstName": "Sami", "lastName": "Trabelsi"}]
                        """, org.springframework.test.json.JsonCompareMode.STRICT));

        verify(repository).findPartnersOf("learner");
        verify(repository, never()).findPartnersOf("victim");
        verify(repository, atMost(1)).record("learner", "Lina", "Ben Ali", ISSUED_AT);
        verify(repository, never()).record(eq("victim"), any(), any(), any());
    }
}
