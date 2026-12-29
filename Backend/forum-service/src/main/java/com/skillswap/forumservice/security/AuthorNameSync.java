package com.skillswap.forumservice.security;

import com.skillswap.forumservice.repository.AnswerRepository;
import com.skillswap.forumservice.repository.TopicRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Garde le même nom sur tous les sujets et réponses d'un membre.
 *
 * Le forum enregistre le nom de l'auteur au moment où il publie. Si le membre change de nom
 * dans Keycloak (ou s'il a publié avant que le forum enregistre les noms), ses anciens posts
 * garderaient un autre nom. À chaque requête d'un membre connecté, on recopie donc son nom
 * actuel (claim "name" du JWT) sur tous ses posts. Un petit cache évite de refaire la mise à jour
 * tant que le nom ne change pas.
 */
@Component
public class AuthorNameSync implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(AuthorNameSync.class);

    private final CurrentUserProvider currentUser;
    private final TopicRepository topics;
    private final AnswerRepository answers;
    private final TransactionTemplate transaction;
    /** Dernier nom recopié pour chaque membre (id -> nom). */
    private final Map<String, String> lastSynced = new ConcurrentHashMap<>();

    public AuthorNameSync(CurrentUserProvider currentUser, TopicRepository topics,
                          AnswerRepository answers, TransactionTemplate transaction) {
        this.currentUser = currentUser;
        this.topics = topics;
        this.answers = answers;
        this.transaction = transaction;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        currentUser.optional().ifPresent(this::sync);
        return true;
    }

    void sync(AuthenticatedUser user) {
        String name = user.name();
        if (name == null || name.isBlank() || name.equals(lastSynced.get(user.id()))) {
            return;
        }
        try {
            transaction.executeWithoutResult(status -> {
                topics.syncAuthorName(user.id(), name);
                answers.syncAuthorName(user.id(), name);
            });
            lastSynced.put(user.id(), name);
        } catch (RuntimeException e) {
            // Un nom pas à jour ne doit jamais bloquer la requête du membre.
            log.warn("Synchronisation du nom de {} impossible : {}", user.id(), e.getMessage());
        }
    }
}
