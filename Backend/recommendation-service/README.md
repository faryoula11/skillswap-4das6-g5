# MS7 · Recommendation Service (SkillSwap — Service Commun Neo4j)

Microservice commun de recommandations basé sur **Spring Boot 3.4 + Spring Data Neo4j (Cypher) + RabbitMQ + Keycloak JWT**.

- **Port** : `8087`
- **Eureka** : `RECOMMENDATION-SERVICE`
- **Routes API Gateway (`:8090`)** : `/api/recommendations/**` et `/recommendation/v3/api-docs`
- **Swagger direct** : `http://localhost:8087/swagger-ui.html`
- **Exchange RabbitMQ partagé** : `skillswap.events` *(TopicExchange, durable, messages JSON)*
- **Coordination** : Amal Jemli (`4DAS6 – Groupe 5`)

---

## 1. Endpoints REST (Tableau 30 — Dossier Technique)

| Méthode | Endpoint | Sécurité | Description |
|---|---|---|---|
| `GET` | `/api/recommendations/skills?userId=&limit=5` | JWT (`USER`/`ADMIN`) | Filtrage collaboratif Cypher : compétences recommandées à apprendre |
| `GET` | `/api/recommendations/teachers?skillId=1&limit=5` | JWT (`USER`/`ADMIN`) | Meilleurs enseignants classés par note moyenne (`RATED`), puis échanges (`TAUGHT`), puis niveau |
| `GET` | `/api/recommendations/stats` | JWT (`ADMIN`) | Statistiques globales du graphe Neo4j (`Member`, `Skill`, relations) |

---

## 2. Démarrer Neo4j (au choix)

**Option A — Docker (recommandé en 1 commande) :**
```bash
docker run -d --name skillswap-neo4j -p 7474:7474 -p 7687:7687 \
  -e NEO4J_AUTH=neo4j/skillswap123 neo4j:5
```
Console Neo4j Browser : `http://localhost:7474` (`neo4j` / `skillswap123`).

**Option B — Neo4j AuraDB Free (Cloud gratuit, sans installation locale) :**
Définir les variables d'environnement `NEO4J_URI`, `NEO4J_USERNAME`, `NEO4J_PASSWORD`.

**Lancer `recommendation-service` avec RabbitMQ & Neo4j actifs :**
```bash
java -jar target/recommendation-service-0.0.1-SNAPSHOT.jar \
  --RECOMMENDATION_RABBIT_AUTO_STARTUP=true \
  --NEO4J_HEALTH_ENABLED=true
```

---

## 3. Répartition des consommateurs RabbitMQ (travail commun)

| Membre | Microservice source | Événement (`routingKey`) | Queue dans MS7 | Effet dans Neo4j | Statut |
|---|---|---|---|---|---|
| **Amal** | `skill-service` | `userskill.created` / `userskill.deleted` | `recommendation.userskill.queue` | Crée/supprime `OFFERS` & `WANTS` | **Fait** (`UserSkillEventListener.java`) |
| **Feryel** | `exchange-service` | `exchange.completed` | `recommendation.exchange.queue` | Crée `LEARNED` & `TAUGHT` | **À ajouter (voir section 4)** |
| **Malek** | `review-service` | `review.created` | `recommendation.review.queue` | Crée/met à jour `RATED {score}` | **À ajouter (voir section 5)** |

> **Important** : Vous n'avez **aucune requête Cypher / Neo4j à écrire**. Les méthodes `recordExchangeCompleted(...)` et `recordReviewCreated(...)` sont déjà implémentées dans `RecommendationGraphService.java`.

---

## 4. Guide détaillé pour Feryel (`exchange-service` → MS7)

### Étape 4.1 — Côté Producteur (dans `Backend/exchange-service`)
Quand un échange passe au statut **`COMPLETED`**, publier un message JSON sur l'exchange **`skillswap.events`** avec la routing key **`exchange.completed`** (en utilisant `Jackson2JsonMessageConverter`).

**Format JSON attendu :**
```json
{
  "eventId": "550e8400-e29b-41d4-a716-446655440001",
  "exchangeId": 42,
  "learnerId": "uuid-keycloak-apprenant",
  "teacherId": "uuid-keycloak-mentor",
  "skillId": 1,
  "skillName": "Spring Boot",
  "occurredAt": "2026-12-15T20:00:00Z"
}
```

### Étape 4.2 — Côté Consommateur (dans la branche `recommendation-service`)

**1) Dans `messaging/RabbitMQConfig.java`**, ajouter la queue et le binding *(la constante `EXCHANGE_COMPLETED_KEY = "exchange.completed"` existe déjà)* :
```java
public static final String EXCHANGE_QUEUE = "recommendation.exchange.queue";

@Bean
public Queue recommendationExchangeQueue() {
    return new Queue(EXCHANGE_QUEUE, true);
}

@Bean
public Binding recommendationExchangeBinding(Queue recommendationExchangeQueue,
                                             TopicExchange skillswapEventsExchange) {
    return BindingBuilder.bind(recommendationExchangeQueue)
        .to(skillswapEventsExchange)
        .with(EXCHANGE_COMPLETED_KEY);
}
```

**2) Créer `messaging/ExchangeCompletedEvent.java`** :
```java
package com.skillswap.recommendationservice.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ExchangeCompletedEvent(
    String eventId,
    Long exchangeId,
    String learnerId,
    String teacherId,
    Long skillId,
    String skillName,
    Instant occurredAt
) {
}
```

**3) Créer `messaging/ExchangeCompletedEventListener.java`** :
```java
package com.skillswap.recommendationservice.messaging;

import com.skillswap.recommendationservice.service.RecommendationGraphService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ExchangeCompletedEventListener {

    private static final Logger log = LoggerFactory.getLogger(ExchangeCompletedEventListener.class);

    private final RecommendationGraphService graphService;
    private final Set<String> processedEventIds = ConcurrentHashMap.newKeySet();

    public ExchangeCompletedEventListener(RecommendationGraphService graphService) {
        this.graphService = graphService;
    }

    @RabbitListener(queues = RabbitMQConfig.EXCHANGE_QUEUE)
    public void handleExchangeCompleted(ExchangeCompletedEvent event) {
        if (event == null || event.learnerId() == null || event.teacherId() == null || event.skillId() == null) {
            log.warn("Événement exchange.completed ignoré (champs manquants) : {}", event);
            return;
        }
        if (event.eventId() != null && !processedEventIds.add(event.eventId())) {
            log.info("Événement exchange.completed déjà traité : eventId={}", event.eventId());
            return;
        }

        graphService.recordExchangeCompleted(
            event.learnerId(),
            event.teacherId(),
            event.skillId(),
            event.skillName(),
            event.exchangeId()
        );
        log.info("Graphe Neo4j mis à jour [exchange.completed] : exchangeId={}, learner={}, teacher={}, skill={}",
            event.exchangeId(), event.learnerId(), event.teacherId(), event.skillName());
    }
}
```

---

## 5. Guide détaillé pour Malek (`review-service` → MS7)

### Étape 5.1 — Côté Producteur (dans `Backend/review-service`)
Lorsqu'un avis est créé après un échange, publier un message JSON sur l'exchange **`skillswap.events`** avec la routing key **`review.created`** (en utilisant `Jackson2JsonMessageConverter`).

**Format JSON attendu :**
```json
{
  "eventId": "550e8400-e29b-41d4-a716-446655440002",
  "exchangeId": 42,
  "reviewerId": "uuid-keycloak-apprenant",
  "ratedUserId": "uuid-keycloak-mentor",
  "skillId": 1,
  "score": 5,
  "occurredAt": "2026-12-15T20:15:00Z"
}
```

### Étape 5.2 — Côté Consommateur (dans la branche `recommendation-service`)

**1) Dans `messaging/RabbitMQConfig.java`**, ajouter la queue et le binding *(la constante `REVIEW_CREATED_KEY = "review.created"` existe déjà)* :
```java
public static final String REVIEW_QUEUE = "recommendation.review.queue";

@Bean
public Queue recommendationReviewQueue() {
    return new Queue(REVIEW_QUEUE, true);
}

@Bean
public Binding recommendationReviewBinding(Queue recommendationReviewQueue,
                                           TopicExchange skillswapEventsExchange) {
    return BindingBuilder.bind(recommendationReviewQueue)
        .to(skillswapEventsExchange)
        .with(REVIEW_CREATED_KEY);
}
```

**2) Créer `messaging/ReviewCreatedEvent.java`** :
```java
package com.skillswap.recommendationservice.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ReviewCreatedEvent(
    String eventId,
    Long exchangeId,
    String reviewerId,
    String ratedUserId,
    Long skillId,
    int score,
    Instant occurredAt
) {
}
```

**3) Créer `messaging/ReviewCreatedEventListener.java`** :
```java
package com.skillswap.recommendationservice.messaging;

import com.skillswap.recommendationservice.service.RecommendationGraphService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ReviewCreatedEventListener {

    private static final Logger log = LoggerFactory.getLogger(ReviewCreatedEventListener.class);

    private final RecommendationGraphService graphService;
    private final Set<String> processedEventIds = ConcurrentHashMap.newKeySet();

    public ReviewCreatedEventListener(RecommendationGraphService graphService) {
        this.graphService = graphService;
    }

    @RabbitListener(queues = RabbitMQConfig.REVIEW_QUEUE)
    public void handleReviewCreated(ReviewCreatedEvent event) {
        if (event == null || event.reviewerId() == null || event.ratedUserId() == null) {
            log.warn("Événement review.created ignoré (champs manquants) : {}", event);
            return;
        }
        if (event.eventId() != null && !processedEventIds.add(event.eventId())) {
            log.info("Événement review.created déjà traité : eventId={}", event.eventId());
            return;
        }

        graphService.recordReviewCreated(
            event.reviewerId(),
            event.ratedUserId(),
            event.skillId(),
            event.score(),
            event.exchangeId()
        );
        log.info("Graphe Neo4j mis à jour [review.created] : exchangeId={}, reviewer={}, rated={}, score={}",
            event.exchangeId(), event.reviewerId(), event.ratedUserId(), event.score());
    }
}
```

---

## 6. Vérification rapide après ajout (Feryel & Malek)
1. Lancer les tests unitaires : `mvn test` (ajouter un test unitaire sur le modèle de `UserSkillEventListenerTest.java`).
2. Vérifier dans RabbitMQ (`http://localhost:15672`) que votre queue est bien bindée à `skillswap.events`.
3. Vérifier dans Neo4j Browser (`http://localhost:7474`) avec :
   ```cypher
   MATCH (n)-[r]->(m) RETURN n, r, m LIMIT 50
   ```
4. Tester `GET /api/recommendations/teachers?skillId=1` et `GET /api/recommendations/skills` depuis Swagger (`http://localhost:8090/swagger-ui.html`).
