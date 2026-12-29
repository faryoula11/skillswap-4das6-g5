package tn.esprit.exchangeservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SkillDetailsResponse(
        Long id,
        String name
) {
}