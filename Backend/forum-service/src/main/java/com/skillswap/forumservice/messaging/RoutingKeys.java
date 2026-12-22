package com.skillswap.forumservice.messaging;

/** Clés de routage utilisées sur l'exchange skillswap.events. */
public final class RoutingKeys {

    /** Consommés : publiés par skill-service quand un membre ajoute / retire une compétence. */
    public static final String USERSKILL_CREATED = "userskill.created";
    public static final String USERSKILL_DELETED = "userskill.deleted";
    public static final String USERSKILL_ALL = "userskill.*";

    /** Publiés par forum-service. */
    public static final String TOPIC_CREATED = "forum.topic.created";
    public static final String ANSWER_CREATED = "forum.answer.created";
    public static final String ANSWER_ACCEPTED = "forum.answer.accepted";

    private RoutingKeys() {
    }
}
