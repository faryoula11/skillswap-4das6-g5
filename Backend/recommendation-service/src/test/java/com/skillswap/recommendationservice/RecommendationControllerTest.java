package com.skillswap.recommendationservice;

import com.skillswap.recommendationservice.controller.RecommendationController;
import com.skillswap.recommendationservice.dto.GraphStatsResponse;
import com.skillswap.recommendationservice.dto.RecommendedSkillResponse;
import com.skillswap.recommendationservice.dto.RecommendedTeacherResponse;
import com.skillswap.recommendationservice.exception.GlobalExceptionHandler;
import com.skillswap.recommendationservice.security.SecurityConfig;
import com.skillswap.recommendationservice.service.RecommendationGraphService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.neo4j.driver.exceptions.ServiceUnavailableException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RecommendationController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class RecommendationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RecommendationGraphService graphService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    @DisplayName("GET /api/recommendations/skills - Sans JWT doit renvoyer 401 Unauthorized (RFC 7807)")
    void shouldRejectUnauthenticatedRequest() throws Exception {
        mockMvc.perform(get("/api/recommendations/skills"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status", is(401)))
            .andExpect(jsonPath("$.title", is("Non authentifié")));
    }

    @Test
    @DisplayName("GET /api/recommendations/skills - Avec JWT USER utilise le subject par défaut et retourne les recommandations")
    void shouldRecommendSkillsForAuthenticatedUser() throws Exception {
        when(graphService.recommendSkillsForUser("amal-sub", 5)).thenReturn(List.of(
            new RecommendedSkillResponse(4L, "Docker", 3L, 2L, "Filtrage collaboratif : 3 pairs similaires.")
        ));

        mockMvc.perform(get("/api/recommendations/skills")
                .with(jwt().jwt(j -> j.subject("amal-sub")).authorities(new SimpleGrantedAuthority("ROLE_USER"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].skillId", is(4)))
            .andExpect(jsonPath("$[0].skillName", is("Docker")))
            .andExpect(jsonPath("$[0].similarPeersCount", is(3)));
    }

    @Test
    @DisplayName("GET /api/recommendations/teachers - Doit retourner les meilleurs enseignants classés")
    void shouldRecommendTeachersForSkill() throws Exception {
        when(graphService.recommendTeachersForSkill(1L, 5)).thenReturn(List.of(
            new RecommendedTeacherResponse("amal-sub", 1L, "Spring Boot", "EXPERT", 4.9, 6L)
        ));

        mockMvc.perform(get("/api/recommendations/teachers")
                .param("skillId", "1")
                .with(jwt().jwt(j -> j.subject("feryel-sub")).authorities(new SimpleGrantedAuthority("ROLE_USER"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].userId", is("amal-sub")))
            .andExpect(jsonPath("$[0].skillName", is("Spring Boot")))
            .andExpect(jsonPath("$[0].averageRating", is(4.9)))
            .andExpect(jsonPath("$[0].completedExchanges", is(6)));
    }

    @Test
    @DisplayName("GET /api/recommendations/stats - Refusé pour USER (403) et autorisé pour ADMIN (200)")
    void shouldProtectStatsEndpointWithAdminRole() throws Exception {
        mockMvc.perform(get("/api/recommendations/stats")
                .with(jwt().jwt(j -> j.subject("user-1")).authorities(new SimpleGrantedAuthority("ROLE_USER"))))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.status", is(403)));

        when(graphService.getGraphStats()).thenReturn(new GraphStatsResponse(10, 14, 22, 15, 8, 6));

        mockMvc.perform(get("/api/recommendations/stats")
                .with(jwt().jwt(j -> j.subject("admin-1")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalMembers", is(10)))
            .andExpect(jsonPath("$.totalSkills", is(14)))
            .andExpect(jsonPath("$.totalOffersRelations", is(22)));
    }

    @Test
    @DisplayName("GET /api/recommendations/skills - Doit renvoyer 400 si limit hors bornes et 503 si Neo4j indisponible")
    void shouldHandleValidationAndNeo4jUnavailableGracefully() throws Exception {
        mockMvc.perform(get("/api/recommendations/skills")
                .param("limit", "100")
                .with(jwt().jwt(j -> j.subject("amal-sub")).authorities(new SimpleGrantedAuthority("ROLE_USER"))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status", is(400)));

        when(graphService.recommendSkillsForUser("amal-sub", 5))
            .thenThrow(new ServiceUnavailableException("Neo4j unreachable"));

        mockMvc.perform(get("/api/recommendations/skills")
                .with(jwt().jwt(j -> j.subject("amal-sub")).authorities(new SimpleGrantedAuthority("ROLE_USER"))))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.status", is(503)))
            .andExpect(jsonPath("$.title", is("Base graphe Neo4j indisponible")));
    }
}
