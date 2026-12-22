# forum-service (MS6) · SkillSwap

Forum de **questions / réponses par compétence** : un membre pose une question sur une
compétence (« Comment débuter en Python ? »), les autres répondent, votent pour les
réponses utiles, et l'auteur choisit la **meilleure réponse**. Un administrateur traite
les **signalements**.

| | |
|---|---|
| Nom Eureka | `FORUM-SERVICE` (`spring.application.name=forum-service`) |
| Port | `8086` |
| Base | MySQL `forum_db` (créée automatiquement) |
| Synchrone 1 | OpenFeign → `skill-service` (`GET /api/skills/{id}`), délai 2 s |
| Synchrone 2 | OpenFeign → `exchange-service` (`GET /api/exchanges/{id}`), délai 2 s |
| Asynchrone 1 | RabbitMQ : publie `forum.*` (recommendation) |
| Asynchrone 2 | RabbitMQ : consomme `userskill.created` / `userskill.deleted` (skill-service) |
| Sécurité | JWT Keycloak (realm `skillswap`, port 8180), comme skill-service |
| Swagger | http://localhost:8086/swagger-ui.html |

## Lancer le service

1. Démarrer MySQL (XAMPP / WAMP / Docker). Par défaut : `root` sans mot de passe.
   Sinon, définir `DB_USER` et `DB_PASSWORD`.
2. (Optionnel) démarrer Eureka (8761), Config Server (8888), RabbitMQ (5672).
   Le service démarre même s'ils sont absents (il affiche seulement des avertissements).
3. Dans IntelliJ : ouvrir le dossier, laisser Maven télécharger les dépendances,
   lancer `ForumServiceApplication`. Ou en ligne de commande : `mvn spring-boot:run`.

Pour tester **le forum seul** (sans Eureka, RabbitMQ, skill-service ni exchange-service) :
profil `local` (IntelliJ : Run > Edit Configurations > Active profiles : `local`).
Ou séparément : `SKILL_CHECK_ENABLED=false`, `EXCHANGE_CHECK_ENABLED=false`.

## Tester avec Postman

Toutes les actions d'écriture demandent un **jeton JWT Keycloak** (même règle que skill-service :
aucun en-tête `X-User-Id`). La lecture du forum (`GET /api/forum/topics/**`) est publique.

1. Obtenir un jeton auprès de Keycloak (realm `skillswap`), par exemple depuis Swagger
   (bouton **Authorize**, client `skillswap-swagger`) ou depuis Postman (onglet Authorization, OAuth 2.0).
2. L'envoyer dans l'en-tête `Authorization: Bearer <jeton>`.

Exemple : créer un sujet

```
POST http://localhost:8086/api/forum/topics
Authorization: Bearer <jeton>
Content-Type: application/json

{ "title": "Comment débuter en Python ?", "content": "Quelles ressources pour commencer ?", "skillId": 4 }
```

Sujet lié à un échange (optionnel) :
```json
{ "title": "Question sur ma séance", "content": "Je n'ai pas compris les boucles.", "skillId": 4, "exchangeId": 12 }
```

L'identifiant du membre est le claim `sub` du jeton ; les rôles viennent de
`realm_access.roles` (et `resource_access.<client>.roles`) : `USER`, `ADMIN`.

## Endpoints (préfixe `/api/forum`)

| Méthode | Endpoint | Rôle | Codes |
|---|---|---|---|
| GET | `/topics?skillId=&q=&view=&author=&sort=&page=&size=` | Le fil (public). `view` = ALL, UNANSWERED, RESOLVED ; `author` = ANYONE, ME, ANSWERED_BY_ME (JWT requis) ; `sort` = RECENT, ANSWERS. Chaque sujet résolu contient `acceptedAnswer` | 200, 400, 401 |
| GET | `/stats` | Chiffres de la page Forum (public) : compteurs, 4 compétences les plus actives, experts actifs | 200 |
| GET | `/topics/{id}` | Consulter un sujet (public) | 200, 404 |
| GET | `/me/topics` | Mes sujets | 200, 401 |
| POST | `/topics` | Créer un sujet (vérifie la compétence) | 201, 400, 401, 404, 503 |
| PUT | `/topics/{id}` | Modifier mon sujet | 200, 400, 401, 403, 404, 409 |
| DELETE | `/topics/{id}` | Supprimer (auteur ou ADMIN) | 204, 401, 403, 404 |
| PATCH | `/topics/{id}/close` | Fermer (auteur ou ADMIN) | 200, 401, 403, 404, 409 |
| GET | `/topics/{id}/answers` | Réponses (meilleure d'abord, puis score) | 200, 404 |
| POST | `/topics/{id}/answers` | Répondre | 201, 400, 401, 404, 409 |
| PUT | `/answers/{id}` | Modifier ma réponse | 200, 400, 401, 403, 404, 409 |
| DELETE | `/answers/{id}` | Supprimer (auteur ou ADMIN) | 204, 401, 403, 404 |
| PATCH | `/answers/{id}/accept` | Meilleure réponse (auteur du sujet) | 200, 401, 403, 404, 409 |
| PUT | `/answers/{id}/vote` | Voter `{ "value": 1 }` ou `-1` | 200, 400, 401, 404, 409 |
| DELETE | `/answers/{id}/vote` | Retirer mon vote | 200, 401, 404 |
| POST | `/reports` | Signaler un sujet ou une réponse | 201, 400, 401, 404, 409 |
| GET | `/admin/reports?status=` | Lister les signalements (ADMIN) | 200, 401, 403 |
| PATCH | `/admin/reports/{id}` | Traiter `{ "accepted": true, "removeContent": true }` (ADMIN) | 200, 400, 401, 403, 404, 409 |

Les erreurs sont au format **Problem Details** (`application/problem+json`).

## Règles métier

- R1 Un sujet porte sur une compétence qui existe (appel synchrone à skill-service ;
  404 si elle n'existe pas, 503 si skill-service ne répond pas en 2 s).
- R2 Seul l'auteur modifie son sujet / sa réponse ; l'auteur ou un ADMIN supprime.
- R3 Un sujet fermé n'accepte plus de réponse ni de modification (409).
- R4 Seul l'auteur du sujet choisit la meilleure réponse : une seule, et pas la sienne.
- R5 Un seul vote (+1 / -1) par membre et par réponse ; pas de vote pour soi.
- R6 Un membre signale un même contenu une seule fois ; l'ADMIN traite les signalements.
- R7 Badge **expert** : une réponse est marquée `expert: true` si son auteur **offre** la
  compétence du sujet. Le forum garde une copie locale (table `skill_experts`) remplie par les
  messages `userskill.created` / `userskill.deleted` de skill-service. Idempotent (`processed_events`).
- R8 Un sujet peut être lié à un **échange** (`exchangeId`, optionnel) : appel synchrone à
  exchange-service ; 404 s'il n'existe pas, 403 si le membre n'y participe pas, 409 s'il
  porte sur une autre compétence, 503 si exchange-service ne répond pas en 2 s.

## Événements RabbitMQ (exchange topic `skillswap.events`)

| Sens | Clé de routage | Contenu (`payload`) | Intérêt |
|---|---|---|---|
| Publié | `forum.topic.created` | topicId, skillId, exchangeId, authorId, title | recommendation : intérêt d'un membre pour une compétence |
| Publié | `forum.answer.created` | answerId, topicId, skillId, authorId, topicAuthorId | statistiques, activité |
| Publié | `forum.answer.accepted` | answerId, topicId, skillId, answerAuthorId, topicAuthorId | recommendation (expertise), credit (bonus éventuel) |
| Consommé | `userskill.created` / `userskill.deleted` (skill-service) | eventId, userId, skillId, type (OFFERED / WANTED) | badge expert (R7) |

Format : `{ "eventId", "type", "occurredAt", "payload": { ... } }`.
Les événements sont envoyés **après** l'enregistrement en base.
File `forum-service.queue` (durable) ; après 3 tentatives, le message part dans
`forum-service.dlq` (file morte).

## Structure du code

```
config/      SecurityConfig, OpenApiConfig
entity/      Topic, Answer, Vote, Report, ProcessedEvent (+ énumérations)
repository/  accès MySQL (Spring Data JPA)
dto/         objets échangés avec le front (records Java)
service/     ForumService (règles métier), SkillVerifier (appel Feign)
client/      SkillClient (OpenFeign), FeignConfig (transmet le JWT)
messaging/   RabbitConfig, ForumEventPublisher, UserEventsListener
security/    CurrentUserProvider (membre connecté lu dans le JWT)
web/         TopicController, AnswerController, ReportController
exception/   exceptions + GlobalExceptionHandler (Problem Details)
```

## Tests

`mvn test` lance des tests de bout en bout sur une base H2 en mémoire ;
skill-service et RabbitMQ y sont simulés, et le membre connecté est un JWT de test.

## Docker Compose (extrait)

```yaml
  mysql-forum:
    image: mysql:8
    environment:
      MYSQL_ALLOW_EMPTY_PASSWORD: "yes"
      MYSQL_DATABASE: forum_db
  forum-service:
    build: ./Backend/forum-service
    ports: ["8086:8086"]
    environment:
      SPRING_PROFILES_ACTIVE: docker
    depends_on: [mysql-forum, rabbitmq, eureka-server]
```

## À ajouter dans les fichiers communs de l'équipe

**API Gateway** (`config-server/.../config/api-gateway.yml`, section `routes`) :

```yaml
        - id: forum-service-route
          uri: lb://FORUM-SERVICE
          predicates:
            - Path=/api/forum/**

        - id: forum-openapi
          uri: lb://FORUM-SERVICE
          predicates:
            - Path=/forum/v3/api-docs
          filters:
            - SetPath=/v3/api-docs
```

**Config Server** : la configuration centralisée du forum est dans
`Backend/config-server/src/main/resources/config/forum-service.yml`.

## À aligner avec l'équipe

- skill-service expose bien `GET /api/skills/{id}` en lecture publique : rien à changer.
- exchange-service : `GET /api/exchanges/{id}` demande un JWT ; le forum transmet celui du membre.
- skill-service publie déjà `userskill.created` / `userskill.deleted` sur `skillswap.events` : rien à changer.
- recommendation-service (commun) : peut écouter `forum.topic.created` pour connaître les intérêts des membres.
- Le dossier `Backend/notification-service` du dépôt est à remplacer par `Backend/forum-service`.
