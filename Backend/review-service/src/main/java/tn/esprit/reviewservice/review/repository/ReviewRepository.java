package tn.esprit.reviewservice.review.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.reviewservice.review.entity.Review;

import java.util.List;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    List<Review> findByReviewedId(String reviewedId);

    List<Review> findByReviewerId(String reviewerId);

    boolean existsByExchangeIdAndReviewerId(Long exchangeId, String reviewerId);

    @Query("select avg(r.rating) from Review r where r.reviewedId = :userId")
    Double findAverageRatingByReviewedId(@Param("userId") String userId);

    @Query("select avg(r.rating) from Review r")
    Double findOverallAverage();
}