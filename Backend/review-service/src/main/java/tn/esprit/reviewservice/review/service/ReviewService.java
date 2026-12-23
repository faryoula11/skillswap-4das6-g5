package tn.esprit.reviewservice.review.service;

import tn.esprit.reviewservice.review.client.ExchangeClient;
import tn.esprit.reviewservice.review.client.ExchangeDto;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tn.esprit.reviewservice.common.exception.ConflictException;
import tn.esprit.reviewservice.common.exception.ResourceNotFoundException;
import tn.esprit.reviewservice.review.dto.ReviewRequest;
import tn.esprit.reviewservice.review.dto.ReviewResponse;
import tn.esprit.reviewservice.review.dto.UpdateReviewRequest;
import tn.esprit.reviewservice.review.entity.Review;
import tn.esprit.reviewservice.review.mapper.ReviewMapper;
import tn.esprit.reviewservice.review.repository.ReviewRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository repository;
    private final ReviewMapper mapper;
    private final ExchangeClient exchangeClient;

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
        return mapper.toResponse(repository.save(mapper.toEntity(request, reviewerId)));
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
            throw new ConflictException("Tu ne peux modifier que tes propres avis");
        review.setRating(request.rating());
        review.setComment(request.comment());
        return mapper.toResponse(repository.save(review));
    }

    public void delete(Long id, String currentUserId) {
        Review review = find(id);
        if (!review.getReviewerId().equals(currentUserId))
            throw new ConflictException("Tu ne peux supprimer que tes propres avis");
        repository.delete(review);
    }

    private Review find(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Avis introuvable : " + id));

    }
    public boolean hasReviewed(Long exchangeId, String reviewerId) {
        return repository.existsByExchangeIdAndReviewerId(exchangeId, reviewerId);
    }
}