package com.skillswap.skillservice;

import com.skillswap.skillservice.consumer.ReviewEventListener;
import com.skillswap.skillservice.dto.ReviewEvent;
import com.skillswap.skillservice.model.Skill;
import com.skillswap.skillservice.repository.SkillRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReviewEventConsumerIntegrationTest {

    @Autowired
    private ReviewEventListener reviewEventListener;

    @Autowired
    private SkillRepository skillRepository;

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Consommateur RabbitMQ review.created / review.deleted - Recalcul idempotent de la note moyenne et exposition dans GET /api/skills/{id}")
    void shouldRecalculateSkillAverageRatingIdempotently() throws Exception {
        Skill docker = skillRepository.findByNameIgnoreCase("Docker")
            .orElseThrow(() -> new IllegalStateException("Compétence 'Docker' introuvable"));
        Long skillId = docker.getId();

        // 1. État initial : 0 avis, note 0.0
        mockMvc.perform(get("/api/skills/{id}", skillId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.averageRating", is(0.0)))
            .andExpect(jsonPath("$.ratingCount", is(0)));

        // 2. Premier avis (rating = 5) -> avg = 5.0, count = 1
        ReviewEvent created1 = new ReviewEvent(
            "evt-review-1", "review.created", 101L, 50L, "user-a", "mentor-amal", skillId, 5, Instant.now()
        );
        reviewEventListener.handleReviewEvent(created1);

        mockMvc.perform(get("/api/skills/{id}", skillId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.averageRating", is(5.0)))
            .andExpect(jsonPath("$.ratingCount", is(1)));

        // 3. Second avis (rating = 3) -> avg = 4.0, count = 2
        ReviewEvent created2 = new ReviewEvent(
            "evt-review-2", "review.created", 102L, 51L, "user-b", "mentor-amal", skillId, 3, Instant.now()
        );
        reviewEventListener.handleReviewEvent(created2);

        // 4. Redelivery du même eventId -> doit être ignoré (idempotence)
        reviewEventListener.handleReviewEvent(created2);

        mockMvc.perform(get("/api/skills/{id}", skillId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.averageRating", is(4.0)))
            .andExpect(jsonPath("$.ratingCount", is(2)));

        // 5. Suppression du 2e avis (rating = 3) -> retour à avg = 5.0, count = 1
        ReviewEvent deleted2 = new ReviewEvent(
            "evt-review-del-2", "review.deleted", 102L, 51L, "user-b", "mentor-amal", skillId, 3, Instant.now()
        );
        reviewEventListener.handleReviewEvent(deleted2);

        mockMvc.perform(get("/api/skills/{id}", skillId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.averageRating", is(5.0)))
            .andExpect(jsonPath("$.ratingCount", is(1)));

        // 6. Suppression du dernier avis (rating = 5) -> retour à avg = 0.0, count = 0
        ReviewEvent deleted1 = new ReviewEvent(
            "evt-review-del-1", "review.deleted", 101L, 50L, "user-a", "mentor-amal", skillId, 5, Instant.now()
        );
        reviewEventListener.handleReviewEvent(deleted1);

        mockMvc.perform(get("/api/skills/{id}", skillId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.averageRating", is(0.0)))
            .andExpect(jsonPath("$.ratingCount", is(0)));
    }

    @Test
    @DisplayName("Consommateur RabbitMQ - Doit ignorer un review.deleted arrivé hors ordre (avant son review.created)")
    void shouldIgnoreOutOfOrderReviewDeleted() throws Exception {
        Skill docker = skillRepository.findByNameIgnoreCase("Docker")
            .orElseThrow(() -> new IllegalStateException("Compétence 'Docker' introuvable"));
        Long skillId = docker.getId();

        // Avis existant (rating = 5)
        reviewEventListener.handleReviewEvent(new ReviewEvent(
            "evt-order-1", "review.created", 301L, 70L, "u1", "mentor-1", skillId, 5, Instant.now()
        ));

        // review.deleted pour un reviewId=999 jamais appliqué -> doit être ignoré !
        reviewEventListener.handleReviewEvent(new ReviewEvent(
            "evt-order-orphan-del", "review.deleted", 999L, 71L, "u2", "mentor-1", skillId, 5, Instant.now()
        ));

        mockMvc.perform(get("/api/skills/{id}", skillId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.averageRating", is(5.0)))
            .andExpect(jsonPath("$.ratingCount", is(1)));
    }

    @Test
    @DisplayName("Consommateur RabbitMQ - Doit ignorer proprement un événement invalide (note hors bornes ou skillId inexistant)")
    void shouldSafelyIgnoreInvalidReviewEvents() {
        reviewEventListener.handleReviewEvent(new ReviewEvent(
            "evt-invalid-rating", "review.created", 200L, 60L, "u1", "u2", 1L, 9, Instant.now()
        ));
        reviewEventListener.handleReviewEvent(new ReviewEvent(
            "evt-unknown-skill", "review.created", 201L, 61L, "u1", "u2", 999999L, 4, Instant.now()
        ));
    }
}
