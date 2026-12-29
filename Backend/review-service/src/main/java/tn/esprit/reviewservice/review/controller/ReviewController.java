package tn.esprit.reviewservice.review.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tn.esprit.reviewservice.review.dto.ReviewRequest;
import tn.esprit.reviewservice.review.dto.ReviewResponse;
import tn.esprit.reviewservice.review.dto.UpdateReviewRequest;
import tn.esprit.reviewservice.review.service.ReviewService;

import java.util.List;

@RestController
@RequestMapping("/api/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService service;

    @PostMapping
    public ResponseEntity<ReviewResponse> create(@Valid @RequestBody ReviewRequest request,
                                                 @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request, jwt.getSubject()));
    }

    @GetMapping("/{id}")
    public ReviewResponse getById(@PathVariable Long id) {
        return service.getById(id);
    }

    @GetMapping("/user/{userId}/received")
    public List<ReviewResponse> getReceived(@PathVariable String userId) {
        return service.getReceived(userId);
    }

    @GetMapping("/user/{userId}/given")
    public List<ReviewResponse> getGiven(@PathVariable String userId) {
        return service.getGiven(userId);
    }

    @GetMapping("/user/{userId}/average")
    public Double getAverage(@PathVariable String userId) {
        return service.getAverage(userId);
    }
    @GetMapping("/exchange/{exchangeId}/reviewer/{reviewerId}/exists")
    public boolean hasReviewed(@PathVariable Long exchangeId,
                               @PathVariable String reviewerId) {
        return service.hasReviewed(exchangeId, reviewerId);
    }

    @PutMapping("/{id}")
    public ReviewResponse update(@PathVariable Long id,
                                 @Valid @RequestBody UpdateReviewRequest request,
                                 @AuthenticationPrincipal Jwt jwt) {
        return service.update(id, request, jwt.getSubject());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id,
                                       @AuthenticationPrincipal Jwt jwt) {
        service.delete(id, jwt.getSubject());
        return ResponseEntity.noContent().build();
    }
}