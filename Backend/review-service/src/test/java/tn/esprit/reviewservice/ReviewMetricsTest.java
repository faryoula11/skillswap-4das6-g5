package tn.esprit.reviewservice;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import tn.esprit.reviewservice.review.metrics.ReviewMetrics;
import tn.esprit.reviewservice.review.repository.ReviewRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class ReviewMetricsTest {

    @Test
    void compteursEtJauges() {
        ReviewRepository repository = mock(ReviewRepository.class);
        when(repository.count()).thenReturn(2L);
        when(repository.findOverallAverage()).thenReturn(4.5);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        ReviewMetrics metrics = new ReviewMetrics(registry, repository);

        metrics.reviewCreated();
        metrics.reviewCreated();
        metrics.reviewDeleted();

        assertEquals(2.0, registry.get("skillswap.reviews.creation").counter().count());
        assertEquals(1.0, registry.get("skillswap.reviews.deletion").counter().count());
        assertEquals(2.0, registry.get("skillswap.reviews.stored").gauge().value());
        assertEquals(4.5, registry.get("skillswap.reviews.rating.average").gauge().value());
    }
}
