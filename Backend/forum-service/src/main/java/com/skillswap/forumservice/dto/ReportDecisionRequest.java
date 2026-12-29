package com.skillswap.forumservice.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Décision de l'administrateur sur un signalement.
 * removeContent = true : le sujet ou la réponse signalé(e) est supprimé(e).
 */
public record ReportDecisionRequest(@NotNull Boolean accepted, boolean removeContent) {
}
