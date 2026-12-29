package tn.esprit.reviewservice.review.service;

import tn.esprit.reviewservice.review.event.ReviewEventPublisher;

import tn.esprit.reviewservice.review.client.ExchangeClient;
import tn.esprit.reviewservice.review.client.ExchangeDto;

import lombok.RequiredArgsConstructor;
import tn.esprit.reviewservice.review.metrics.ReviewMetrics;
import org.springframework.stereotype.Service;
import tn.esprit.reviewservice.common.exception.ConflictException;
import tn.esprit.reviewservice.common.exception.ResourceNotFoundException;
import tn.esprit.reviewservice.review.dto.ReviewRequest;
import tn.esprit.reviewservice.review.dto.ReviewResponse;
import tn.esprit.reviewservice.review.dto.UpdateReviewRequest;
import tn.esprit.reviewservice.review.entity.Review;
import tn.esprit.reviewservice.review.mapper.ReviewMapper;
import tn.esprit.reviewservice.review.repository.ReviewRepository;
import tn.esprit.reviewservice.common.exception.ForbiddenException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository repository;
    private final ReviewMapper mapper;
    private final ExchangeClient exchangeClient;
    private final ReviewEventPublisher publisher;
    private final ReviewMetrics metrics;

    public ReviewResponse create(ReviewRequest request, String reviewerId) {
        if (reviewerId.equals(request.reviewedId()))
            throw new ConflictException("Tu ne peux pas t'évaluer toi-même");
        if (repository.existsByExchangeIdAndReviewerId(request.exchangeId(), reviewerId))
            throw new ConflictException("Tu as déjà donné un avis pour cet échange");
        ExchangeDto exchange = exchangeClient.getById(request.exchangeId());
        if (!"COMPLETED".equals(exchange.status()))
            throw new ConflictException("L'échange n'est pas encore terminé");
        String other;
        if (reviewerId.equals(exchange.requesterKeycloakId()))
            other = exchange.receiverKeycloakId();
        else if (reviewerId.equals(exchange.receiverKeycloakId()))
            other = exchange.requesterKeycloakId();
        else
            throw new ConflictException("Tu n'as pas participé à cet échange");
        if (!request.reviewedId().equals(other))
            throw new ConflictException("Tu peux évaluer seulement l'autre participant de l'échange");
        Review saved = repository.save(mapper.toEntity(request, reviewerId));
        metrics.reviewCreated();
        publisher.publish("review.created", saved, exchange.skillId());
        return mapper.toResponse(saved);
    }

    public ReviewResponse getById(Long id) {
        return mapper.toResponse(find(id));
    }

    public List<ReviewResponse> getReceived(String userId) {
        return repository.findByReviewedId(userId).stream().map(mapper::toResponse).toList();
    }

    public List<ReviewResponse> getGiven(String userId) {
        return repository.findByReviewerId(userId).stream().map(mapper::toResponse).toList();
    }

    public Double getAverage(String userId) {
        Double average = repository.findAverageRatingByReviewedId(userId);
        return average != null ? average : 0.0;
    }

    public ReviewResponse update(Long id, UpdateReviewRequest request, String currentUserId) {
        Review review = find(id);
        if (!review.getReviewerId().equals(currentUserId))
            throw new ForbiddenException("Tu ne peux modifier que tes propres avis");
        Long skillId = findSkillId(review);
        publisher.publish("review.deleted", review, skillId);
        review.setRating(request.rating());
        review.setComment(request.comment());
        Review saved = repository.save(review);
        publisher.publish("review.created", saved, skillId);
        return mapper.toResponse(saved);
    }

    public void delete(Long id, String currentUserId) {
        Review review = find(id);
        if (!review.getReviewerId().equals(currentUserId))
            throw new ForbiddenException("Tu ne peux supprimer que tes propres avis");
        Long skillId = findSkillId(review);
        repository.delete(review);
        metrics.reviewDeleted();
        publisher.publish("review.deleted", review, skillId);
    }

    private Long findSkillId(Review review) {
        try {
            return exchangeClient.getById(review.getExchangeId()).skillId();
        } catch (feign.FeignException e) {
            return null;
        }
    }

    private Review find(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Avis introuvable : " + id));

    }
    public boolean hasReviewed(Long exchangeId, String reviewerId) {
        return repository.existsByExchangeIdAndReviewerId(exchangeId, reviewerId);
    }
}