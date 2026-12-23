package tn.esprit.skillswap.learning.dto;

public record BadgeResponse(Long id, String code, String name, String description, int minScore) {
}
