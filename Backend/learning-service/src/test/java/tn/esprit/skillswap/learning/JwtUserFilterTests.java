package tn.esprit.skillswap.learning;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Identite lue dans le JWT, sans les en-tetes X-User-* de la Gateway. */
@SpringBootTest
@AutoConfigureMockMvc
class JwtUserFilterTests {

    @Autowired MockMvc mvc;
    @MockBean JwtDecoder decoder;

    private void token(String value, String subject, String role) {
        when(decoder.decode(value)).thenReturn(Jwt.withTokenValue(value).header("alg", "RS256").subject(subject)
                .claim("realm_access", Map.of("roles", List.of(role))).build());
    }

    private static MockHttpServletRequestBuilder allCertificates(String token) {
        return get("/api/certificates").header("Authorization", "Bearer " + token);
    }

    @Test
    void lIdentiteVientDuToken() throws Exception {
        token("admin", "teacher-id", "ADMIN");
        mvc.perform(allCertificates("admin")).andExpect(status().isOk());
        mvc.perform(get("/api/badges/me").header("Authorization", "Bearer admin")).andExpect(status().isOk());
    }

    @Test
    void lesEnTetesFalsifiesSontIgnores() throws Exception {
        token("user", "learner-id", "USER");
        mvc.perform(allCertificates("user")
                        .header("X-User-Id", "teacher-id").header("X-User-Roles", "ADMIN"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unTokenInvalideEstRefuse() throws Exception {
        when(decoder.decode("mauvais")).thenThrow(new BadJwtException("signature"));
        mvc.perform(get("/api/badges/me").header("Authorization", "Bearer mauvais").header("X-User-Id", "x"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void keycloakInjoignableDonne503() throws Exception {
        when(decoder.decode("panne")).thenThrow(new JwtException("connexion refusee"));
        mvc.perform(get("/api/badges/me").header("Authorization", "Bearer panne")).andExpect(status().isServiceUnavailable());
    }
}
