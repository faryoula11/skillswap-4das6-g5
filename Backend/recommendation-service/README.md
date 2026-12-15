# MS7 · Recommendation Service (SkillSwap — Service Commun Neo4j)

Microservice commun de recommandations basé sur **Spring Boot 3.4 + Spring Data Neo4j (Cypher) + RabbitMQ + Keycloak JWT**.

- **Port** : `8087`
- **Eureka** : `RECOMMENDATION-SERVICE`
- **Routes API Gateway (`:8090`)** : `/api/recommendations/**` et `/recommendation/v3/api-docs`
- **Swagger direct** : `http://localhost:8087/swagger-ui.html`
- **Coordination** : Amal Jemli (`4DAS6 – Groupe 5`)

---

## 1. Endpoints REST (Tableau 30 — Dossier Technique)

| Méthode | Endpoint | Sécurité | Description |
|---|---|---|---|
| `GET` | `/api/recommendations/skills?userId=&limit=5` | JWT (`USER`/`ADMIN`) | Filtrage collaboratif Cypher : compétences recommandées à apprendre |
| `GET` | `/api/recommendations/teachers?skillId=1&limit=5` | JWT (`USER`/`ADMIN`) | Meilleurs enseignants classés par note moyenne (`RATED`) puis échanges (`TAUGHT`) |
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
Passer les variables d'environnement `NEO4J_URI`, `NEO4J_USERNAME`, `NEO4J_PASSWORD`.

Pour activer l'écoute RabbitMQ au démarrage :
```bash
java -jar target/recommendation-service-0.0.1-SNAPSHOT.jar \
  --RECOMMENDATION_RABBIT_AUTO_STARTUP=true \
  --NEO4J_HEALTH_ENABLED=true
```

---

## 3. Guide pour les coéquipiers (ajouter votre consommateur)

Le consommateur **Amal (`skill-service` — `userskill.created` / `userskill.deleted`)** est déjà actif dans `UserSkillEventListener.java`.

Les méthodes Neo4j pour vos domaines sont **déjà prêtes** dans `RecommendationGraphService.java` :

- **Feryel (`exchange-service`)** : créer `ExchangeCompletedEventListener` écoutant `exchange.completed` sur `skillswap.events` et appeler :
  ```java
  graphService.recordExchangeCompleted(learnerId, teacherId, skillId, skillName, exchangeId);
  ```
- **Malek (`review-service`)** : créer `ReviewCreatedEventListener` écoutant `review.created` sur `skillswap.events` et appeler :
  ```java
  graphService.recordReviewCreated(reviewerId, ratedUserId, skillId, score, exchangeId);
  ```
