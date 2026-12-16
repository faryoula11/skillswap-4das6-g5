package tn.esprit.reviewservice.review.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
                                                 @RequestHeader("X-User-Id") String userId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request, userId));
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

    @PutMapping("/{id}")
    public ReviewResponse update(@PathVariable Long id,
                                 @Valid @RequestBody UpdateReviewRequest request,
                                 @RequestHeader("X-User-Id") String userId) {
        return service.update(id, request, userId);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id,
                                       @RequestHeader("X-User-Id") String userId) {
        service.delete(id, userId);
        return ResponseEntity.noContent().build();
    }
}