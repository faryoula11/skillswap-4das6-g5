package com.skillswap.forumservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Ce que forum-service lit dans la réponse de skill-service (les autres champs sont ignorés). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SkillDto(Long id, String name) {
}
