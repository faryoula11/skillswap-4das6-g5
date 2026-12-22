package com.skillswap.forumservice.repository;

import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;
import com.skillswap.forumservice.dto.TopicAuthor;
import com.skillswap.forumservice.dto.TopicView;
import com.skillswap.forumservice.entity.Answer;
import com.skillswap.forumservice.entity.Topic;

/**
 * Critères de recherche du fil, combinés selon les filtres choisis dans le front :
 * compétence, mot-clé, état (sans réponse, résolus) et auteur (mes questions, mes réponses).
 */
public final class TopicSpecifications {

    private TopicSpecifications() {
    }

    public static Specification<Topic> skill(Long skillId) {
        return (root, query, cb) -> skillId == null ? null : cb.equal(root.get("skillId"), skillId);
    }

    /** pattern déjà en minuscules et entouré de % ("%java%"). */
    public static Specification<Topic> keyword(String pattern) {
        return (root, query, cb) -> pattern == null ? null : cb.or(
                cb.like(cb.lower(root.get("title")), pattern),
                cb.like(cb.lower(root.get("content")), pattern));
    }

    public static Specification<Topic> view(TopicView view) {
        return (root, query, cb) -> switch (view) {
            case ALL -> null;
            case UNANSWERED -> cb.equal(root.get("answerCount"), 0);
            case RESOLVED -> cb.isNotNull(root.get("acceptedAnswerId"));
        };
    }

    public static Specification<Topic> author(TopicAuthor author, String userId) {
        return (root, query, cb) -> switch (author) {
            case ANYONE -> null;
            case ME -> cb.equal(root.get("authorId"), userId);
            case ANSWERED_BY_ME -> {
                Subquery<Long> answered = query.subquery(Long.class);
                var answer = answered.from(Answer.class);
                answered.select(answer.get("topic").get("id"))
                        .where(cb.equal(answer.get("authorId"), userId));
                yield root.get("id").in(answered);
            }
        };
    }
}
