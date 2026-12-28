package com.skillswap.forumservice.dto;

/** Règles actuelles du forum (GET /api/forum/rules), pour que le front affiche les mêmes limites. */
public record ForumRulesResponse(int minAnswerLength) {
}
