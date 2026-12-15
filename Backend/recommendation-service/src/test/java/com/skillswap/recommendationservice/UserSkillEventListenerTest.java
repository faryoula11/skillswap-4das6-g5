package com.skillswap.recommendationservice;

import com.skillswap.recommendationservice.messaging.UserSkillEvent;
import com.skillswap.recommendationservice.messaging.UserSkillEventListener;
import com.skillswap.recommendationservice.service.RecommendationGraphService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserSkillEventListenerTest {

    @Mock
    private RecommendationGraphService graphService;

    private UserSkillEventListener listener;

    @BeforeEach
    void setUp() {
        listener = new UserSkillEventListener(graphService);
    }

    @Test
    @DisplayName("userskill.created (OFFERED) doit créer la relation OFFERS et ignorer les doublons par eventId")
    void shouldHandleUserSkillCreatedOfferedIdempotently() {
        UserSkillEvent event = new UserSkillEvent(
            "evt-001", "userskill.created", 10L, "amal-uuid", 1L, "Spring Boot", "OFFERED", "EXPERT", Instant.now()
        );

        listener.handleUserSkillEvent(event);
        listener.handleUserSkillEvent(event); // doublon -> doit être ignoré

        verify(graphService, times(1))
            .upsertUserSkillOffered("amal-uuid", 1L, "Spring Boot", 10L, "EXPERT");
        verifyNoMoreInteractions(graphService);
    }

    @Test
    @DisplayName("userskill.created (WANTED) doit créer la relation WANTS dans Neo4j")
    void shouldHandleUserSkillCreatedWanted() {
        UserSkillEvent event = new UserSkillEvent(
            "evt-002", "userskill.created", 11L, "amal-uuid", 8L, "Figma UI/UX", "WANTED", "BEGINNER", Instant.now()
        );

        listener.handleUserSkillEvent(event);

        verify(graphService, times(1))
            .upsertUserSkillWanted("amal-uuid", 8L, "Figma UI/UX", 11L, "BEGINNER");
    }

    @Test
    @DisplayName("userskill.deleted doit supprimer la relation dans Neo4j")
    void shouldHandleUserSkillDeleted() {
        UserSkillEvent event = new UserSkillEvent(
            "evt-003", "userskill.deleted", 10L, "amal-uuid", 1L, "Spring Boot", "OFFERED", "EXPERT", Instant.now()
        );

        listener.handleUserSkillEvent(event);

        verify(graphService, times(1))
            .removeUserSkillRelation("amal-uuid", 1L, "OFFERED");
    }
}
