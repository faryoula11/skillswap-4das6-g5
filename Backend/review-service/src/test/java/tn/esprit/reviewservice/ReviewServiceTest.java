package tn.esprit.reviewservice;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.reviewservice.common.exception.ConflictException;
import tn.esprit.reviewservice.common.exception.ForbiddenException;
import tn.esprit.reviewservice.review.client.ExchangeClient;
import tn.esprit.reviewservice.review.client.ExchangeDto;
import tn.esprit.reviewservice.review.dto.ReviewRequest;
import tn.esprit.reviewservice.review.dto.ReviewResponse;
import tn.esprit.reviewservice.review.entity.Review;
import tn.esprit.reviewservice.review.event.ReviewEventPublisher;
import tn.esprit.reviewservice.review.mapper.ReviewMapper;
import tn.esprit.reviewservice.review.metrics.ReviewMetrics;
import tn.esprit.reviewservice.review.repository.ReviewRepository;
import tn.esprit.reviewservice.review.service.ReviewService;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock ReviewRepository repository;
    @Mock ReviewMapper mapper;
    @Mock ExchangeClient exchangeClient;
    @Mock ReviewEventPublisher publisher;
    @Mock ReviewMetrics metrics;
    @InjectMocks ReviewService service;

    private final ReviewRequest request = new ReviewRequest(10L, "bob", 5, "Super");

    private ExchangeDto exchange(String status) {
        return new ExchangeDto(10L, status, "alice", "bob", 3L);
    }

    @Test
    void create_echangeTermine_enregistreEtPublie() {
        Review review = Review.builder().exchangeId(10L).reviewerId("alice").reviewedId("bob").rating(5).build();
        ReviewResponse expected = new ReviewResponse(1L, 10L, "alice", "bob", 5, "Super", null, null);
        when(exchangeClient.getById(10L)).thenReturn(exchange("COMPLETED"));
        when(mapper.toEntity(request, "alice")).thenReturn(review);
        when(repository.save(review)).thenReturn(review);
        when(mapper.toResponse(review)).thenReturn(expected);

        assertEquals(expected, service.create(request, "alice"));
        verify(publisher).publish("review.created", review, 3L);
        verify(metrics).reviewCreated();
    }

    @Test
    void create_soiMeme_refuse() {
        assertThrows(ConflictException.class, () -> service.create(request, "bob"));
        verify(repository, never()).save(any());
    }

    @Test
    void create_doubleAvis_refuse() {
        when(repository.existsByExchangeIdAndReviewerId(10L, "alice")).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.create(request, "alice"));
        verify(repository, never()).save(any());
    }

    @Test
    void create_echangeNonTermine_refuse() {
        when(exchangeClient.getById(10L)).thenReturn(exchange("PENDING"));

        assertThrows(ConflictException.class, () -> service.create(request, "alice"));
        verify(repository, never()).save(any());
    }

    @Test
    void create_nonParticipant_refuse() {
        when(exchangeClient.getById(10L)).thenReturn(exchange("COMPLETED"));

        assertThrows(ConflictException.class, () -> service.create(request, "charlie"));
        verify(repository, never()).save(any());
    }

    @Test
    void delete_avisDUnAutre_interdit() {
        Review review = Review.builder().id(1L).reviewerId("alice").build();
        when(repository.findById(1L)).thenReturn(Optional.of(review));

        assertThrows(ForbiddenException.class, () -> service.delete(1L, "bob"));
        verify(repository, never()).delete(any());
    }

    @Test
    void getAverage_sansAvis_retourneZero() {
        when(repository.findAverageRatingByReviewedId("bob")).thenReturn(null);

        assertEquals(0.0, service.getAverage("bob"));
    }

    @Test
    void request_noteHorsBornes_invalide() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var errors = factory.getValidator().validate(new ReviewRequest(10L, "bob", 6, "x"));
            assertEquals(1, errors.size());
        }
    }
}
