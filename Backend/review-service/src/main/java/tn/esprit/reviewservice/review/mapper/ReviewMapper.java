package tn.esprit.reviewservice.review.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.reviewservice.review.dto.ReviewRequest;
import tn.esprit.reviewservice.review.dto.ReviewResponse;
import tn.esprit.reviewservice.review.entity.Review;

@Component
public class ReviewMapper {

    public Review toEntity(ReviewRequest request, String reviewerId) {
        return Review.builder()
                .exchangeId(request.exchangeId())
                .reviewerId(reviewerId)
                .reviewedId(request.reviewedId())
                .rating(request.rating())
                .comment(request.comment())
                .build();
    }

    public ReviewResponse toResponse(Review review) {
        return new ReviewResponse(
                review.getId(),
                review.getExchangeId(),
                review.getReviewerId(),
                review.getReviewedId(),
                review.getRating(),
                review.getComment(),
                review.getCreatedAt(),
                review.getUpdatedAt());
    }
}