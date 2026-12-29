package com.skillswap.forumservice.dto;

/** "Afficher" dans le menu Filtres du front. ME et ANSWERED_BY_ME demandent d'être connecté. */
public enum TopicAuthor {
    /** Les sujets de tout le monde. */
    ANYONE,
    /** Mes questions. */
    ME,
    /** Les sujets où j'ai répondu. */
    ANSWERED_BY_ME
}
