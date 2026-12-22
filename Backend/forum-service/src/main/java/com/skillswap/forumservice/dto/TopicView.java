package com.skillswap.forumservice.dto;

/** État des sujets à afficher (pastilles Tous / Sans réponse / Résolus du front). */
public enum TopicView {
    ALL,
    /** Aucune réponse pour l'instant. */
    UNANSWERED,
    /** Une meilleure réponse a été choisie. */
    RESOLVED
}
