package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Nom affiché d'un membre")
public record MemberNameResponse(
    @Schema(description = "Identifiant Keycloak du membre", example = "amal-uuid")
    String userId,
    @Schema(description = "Nom affiché", example = "Amal Jemli")
    String name
) {
}
