package tn.esprit.reviewservice.review.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import tn.esprit.reviewservice.review.repository.ReviewRepository;

@Component
public class ReviewMetrics {

    private final Counter created;
    private final Counter deleted;

    public ReviewMetrics(MeterRegistry registry, ReviewRepository repository) {
        created = Counter.builder("skillswap.reviews.creation")
                .description("Avis crees depuis le demarrage")
                .register(registry);
        deleted = Counter.builder("skillswap.reviews.deletion")
                .description("Avis supprimes depuis le demarrage")
                .register(registry);
        Gauge.builder("skillswap.reviews.stored", repository, r -> r.count())
                .description("Avis enregistres en base")
                .register(registry);
        Gauge.builder("skillswap.reviews.rating.average", repository, r -> {
                    Double average = r.findOverallAverage();
                    return average != null ? average : 0.0;
                })
                .description("Note moyenne de tous les avis")
                .register(registry);
    }

    public void reviewCreated() {
        created.increment();
    }

    public void reviewDeleted() {
        deleted.increment();
    }
}
