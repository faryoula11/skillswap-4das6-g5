# learning-service (MS1) — Suivi des acquis et évaluation

Microservice SkillSwap : après un échange, l'apprenant passe un quiz lié à la compétence échangée.
Le service corrige automatiquement les QCM, calcule le score, valide la compétence à partir du seuil (70 % par défaut),
attribue un badge de réussite et suit la progression de chaque apprenant.

| | |
|---|---|
| Eureka | `LEARNING-SERVICE` |
| Port | `8081` |
| Base | H2 privée (aucune clé étrangère vers un autre service) |
| Java / Spring Boot | 17 / 3.3.5 |
| Accès (via la Gateway) | `/api/quizzes/**`, `/api/questions/**`, `/api/attempts/**`, `/api/badges/**`, `/api/progress/**` |

## Lancer

```bash
mvn test              # 19 tests (6 unitaires + 13 d'API)
mvn spring-boot:run   # http://localhost:8081
```

- Swagger : http://localhost:8081/swagger-ui.html
- Console H2 : http://localhost:8081/h2-console (JDBC URL `jdbc:h2:mem:learningdb`, utilisateur `sa`, mot de passe vide)

## Eureka et API Gateway

| Module | Port | Rôle |
|---|---|---|
| `learning-eureka-server` | 8761 | Serveur de découverte (`@EnableEurekaServer`) |
| `learning-service` | 8081 (+ 8091) | Client Eureka, nom `LEARNING-SERVICE` |
| `learning-api-gateway` | 8090 | Point d'entrée unique : `/api/**` vers `lb://LEARNING-SERVICE` |

Ordre de lancement : `learning-eureka-server`, puis `learning-service` (une ou deux instances), puis `learning-api-gateway`.

```bash
# 2e instance de learning-service
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8091
# appel via la Gateway (répartition de charge entre 8081 et 8091)
curl http://localhost:8090/api/badges
```

Dashboard Eureka (http://localhost:8761) : `LEARNING-SERVICE` en 2 instances (8081 et 8091) et `LEARNING-API-GATEWAY` (8090).

![Instances enregistrées dans Eureka](docs/images/eureka-dashboard-instances.png)

![Statut du serveur Eureka](docs/images/eureka-dashboard-status.png)

## Identité de l'appelant

Derrière la Gateway, le JWT Keycloak est validé par la Gateway qui transmet deux en-têtes :

- `X-User-Id` : claim `sub` (obligatoire sauf pour la lecture publique, sinon **401**)
- `X-User-Roles` : rôles séparés par des virgules (`USER`, `ADMIN`)

En développement, on les envoie à la main (Swagger, curl, Postman).

## Endpoints

| Méthode | Endpoint | Description | Codes |
|---|---|---|---|
| POST | `/api/quizzes` | Créer un quiz (DRAFT) | 201, 400, 401 |
| GET | `/api/quizzes?skillId=&status=&page=&size=` | Rechercher (paginé) | 200, 400 |
| GET | `/api/quizzes/{id}` | Quiz complet avec bonnes réponses (créateur ou ADMIN) | 200, 401, 403, 404 |
| GET | `/api/quizzes/{id}/take` | Quiz sans les bonnes réponses (apprenant) | 200, 404, 409 |
| PUT | `/api/quizzes/{id}` | Modifier (DRAFT, créateur ou ADMIN) | 200, 400, 401, 403, 404, 409 |
| DELETE | `/api/quizzes/{id}` | Supprimer (sans tentative) | 204, 401, 403, 404, 409 |
| PATCH | `/api/quizzes/{id}/publish` | Publier | 200, 401, 403, 404, 409 |
| PATCH | `/api/quizzes/{id}/archive` | Archiver | 200, 401, 403, 404, 409 |
| POST | `/api/quizzes/{id}/questions` | Ajouter une question | 201, 400, 401, 403, 404, 409 |
| PUT | `/api/questions/{id}` | Modifier une question | 200, 400, 401, 403, 404, 409 |
| DELETE | `/api/questions/{id}` | Supprimer une question | 204, 401, 403, 404, 409 |
| POST | `/api/quizzes/{id}/attempts` | Passer un quiz (correction, score, badge) | 201, 400, 401, 404, 409 |
| GET | `/api/attempts/me` | Mes tentatives (paginé) | 200, 400, 401 |
| GET | `/api/attempts/{id}` | Une tentative (propriétaire ou ADMIN) | 200, 401, 403, 404 |
| GET | `/api/progress/me` | Ma progression par compétence | 200, 401 |
| GET | `/api/badges` | Catalogue des badges | 200 |
| GET | `/api/badges/me` | Mes badges | 200, 401 |
| POST / PUT / DELETE | `/api/badges[/{id}]` | Gérer les badges (ADMIN) | 201/200/204, 400, 401, 403, 404, 409 |

## Règles métier

- Un quiz est modifiable seulement en `DRAFT` ; il n'est passable qu'une fois `PUBLISHED`.
- Une question a 2 à 6 options, au moins une bonne et une mauvaise réponse.
- Une question est juste si les options choisies sont exactement les bonnes options.
- Score = points obtenus / points totaux × 100 (arrondi). Réussite si score ≥ seuil du quiz.
- 3 tentatives maximum par quiz et par apprenant (`learning.attempts.max-per-quiz`).
- Le badge attribué est le plus élevé dont le seuil est atteint (BRONZE 70, SILVER 85, GOLD 95), une seule fois par compétence.

## Événements (publiés après le commit)

| Routing key | Quand | Consommateurs prévus |
|---|---|---|
| `assessment.passed` | Tentative réussie | skill-service (compétence validée), notification-service (félicitations) |
| `badge.awarded` | Nouveau badge obtenu | notification-service (« Vous avez obtenu le badge … »), skill-service (badge affiché sur la compétence) |

Pour l'instant ils sont écrits dans les logs (`LearningEventLogger`) ; l'étape RabbitMQ du guide les envoie sur l'exchange `skillswap.events`.

## Scénario complet (curl)

```bash
H='Content-Type: application/json'
# 1. le formateur crée un quiz et une question, puis le publie
curl -s -X POST localhost:8081/api/quizzes -H "$H" -H 'X-User-Id: formateur1' \
  -d '{"skillId":10,"title":"Quiz Java","passingScore":70}'
curl -s -X POST localhost:8081/api/quizzes/1/questions -H "$H" -H 'X-User-Id: formateur1' \
  -d '{"content":"Que signifie JVM ?","points":1,"options":[{"label":"Java Virtual Machine","correct":true},{"label":"Java Visual Mode","correct":false}]}'
curl -s -X PATCH localhost:8081/api/quizzes/1/publish -H 'X-User-Id: formateur1'
# 2. l'apprenant voit le quiz (sans les bonnes réponses) et le passe
curl -s localhost:8081/api/quizzes/1/take
curl -s -X POST localhost:8081/api/quizzes/1/attempts -H "$H" -H 'X-User-Id: apprenant1' \
  -d '{"exchangeId":1,"answers":[{"questionId":1,"selectedOptionIds":[1]}]}'
# 3. progression et badges
curl -s localhost:8081/api/progress/me -H 'X-User-Id: apprenant1'
curl -s localhost:8081/api/badges/me -H 'X-User-Id: apprenant1'
```

## Structure

```
src/main/java/tn/esprit/skillswap/learning
├── model/        Quiz, Question, AnswerOption, Attempt, AttemptAnswer, Badge, UserBadge, Progress
├── repository/   interfaces Spring Data JPA
├── dto/          records de requête et de réponse (validation)
├── service/      QuizService, AttemptService, BadgeService, ProgressService
├── controller/   Quiz, Question, Attempt, Badge, Progress
├── exception/    erreurs métier + ApiExceptionHandler (Problem Details)
├── event/        LearningEvent + LearningEventLogger
├── integration/  ExchangeGateway, SkillGateway (appels sortants vers exchange-service et skill-service)
├── util/         ScoreCalculator, Auth
└── config/       CORS, badges par défaut
```
