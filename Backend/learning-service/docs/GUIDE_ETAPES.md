---
title: "Guide pas à pas : construire le learning-service (MS1)"
subtitle: "SkillSwap · ESPRIT 4DAS6 · Groupe 5 · Emna Trabelsi"
---

# Comment lire ce guide

Chaque étape donne : **l'objectif**, **les fichiers à créer**, **ce qu'il faut comprendre**, **comment tester** et **le commit Git** à faire. Le projet complet est fourni ; l'idée est de le reconstruire dans cet ordre, en testant après chaque étape, pour pouvoir expliquer chaque partie devant l'enseignante.

Règle d'or : **un commit par étape**, sur la branche `feature/learning-service`. Cela donne un historique Git lisible (critère I3 de la grille : projet créé et contribution Git).

# Vue d'ensemble

| Élément | Choix |
|---|---|
| Rôle | Évaluer l'acquis de l'apprenant après un échange (quiz, score, badge, progression) |
| Port / Eureka | 8081 / `LEARNING-SERVICE` |
| Base | H2 privée (aucune clé étrangère vers un autre service : `skillId` et `exchangeId` sont de simples identifiants) |
| Entités | Quiz, Question, AnswerOption, Attempt, AttemptAnswer, Badge, UserBadge, Progress |
| Technologies | Java 17, Spring Boot 3.3.5, Spring Data JPA, Bean Validation, springdoc (Swagger) |

Les couches, toujours dans le même ordre : **model → repository → dto → service → controller**. Un contrôleur ne parle jamais directement à la base ; il appelle un service, qui appelle un repository.

# Étape 0 · Prérequis

- JDK **17** (`java -version`), Maven 3.9 (`mvn -v`), Git, IntelliJ ou VS Code.
- Le dépôt GitHub du groupe cloné, puis la branche de travail :

```bash
git checkout develop
git pull
git checkout -b feature/learning-service
```

# Étape 1 · Créer le projet Spring Boot

**Objectif** : un projet vide qui démarre.

Aller sur https://start.spring.io et choisir : Maven, Java 17, Spring Boot 3.3.5, Group `tn.esprit.skillswap`, Artifact `learning-service`, dépendances **Spring Web, Spring Data JPA, Validation, H2 Database**. Ajouter ensuite springdoc dans le `pom.xml` :

```xml
<dependency>
  <groupId>org.springdoc</groupId>
  <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
  <version>2.6.0</version>
</dependency>
```

Placer le projet dans `Backend/learning-service/`.

**À comprendre** : `spring-boot-starter-web` = API REST, `data-jpa` = accès base de données, `validation` = contrôle de saisie, `h2` = base en mémoire pour le développement.

**Test** : `mvn spring-boot:run` démarre sans erreur.

**Commit** : `chore: initialise learning-service (Spring Boot 3.3.5, Java 17)`

# Étape 2 · Configuration

**Fichier** : `src/main/resources/application.properties`

```properties
spring.application.name=learning-service
server.port=8081
spring.datasource.url=jdbc:h2:mem:learningdb;DB_CLOSE_DELAY=-1
spring.h2.console.enabled=true
spring.jpa.hibernate.ddl-auto=update
spring.jpa.open-in-view=false
learning.attempts.max-per-quiz=3
learning.exchange.verify=false
```

**À comprendre** : `ddl-auto=update` crée les tables à partir des entités ; `open-in-view=false` oblige à garder l'accès base dans les services (bonne pratique) ; `learning.*` sont nos propres paramètres métier, modifiables sans toucher au code.

**Test** : ouvrir http://localhost:8081/h2-console.

**Commit** : `chore: configure port 8081, H2 and business properties`

# Étape 3 · Le modèle (entités JPA)

**Fichiers** : package `model/` : `QuizStatus`, `ProgressStatus` (enums), puis `Quiz`, `Question`, `AnswerOption`, `Attempt`, `AttemptAnswer`, `Badge`, `UserBadge`, `Progress`.

Relations à connaître par cœur :

- Quiz **1 — N** Question **1 — N** AnswerOption (cascade + `orphanRemoval` : supprimer une question supprime ses options).
- Attempt **N — 1** Quiz ; Attempt **1 — N** AttemptAnswer.
- UserBadge **N — 1** Badge ; Progress : une ligne par couple (apprenant, compétence).

Exemple d'entité (extrait de `Quiz`) :

```java
@Entity
@Table(name = "quiz")
public class Quiz {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long skillId;            // identifiant dans skill-service, pas de clé étrangère

    @Enumerated(EnumType.STRING)
    private QuizStatus status = QuizStatus.DRAFT;

    @OneToMany(mappedBy = "quiz", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Question> questions = new ArrayList<>();
}
```

**À comprendre** :

- `skillId`, `exchangeId`, `learnerId` sont des **identifiants simples** : c'est la règle « une base par service ».
- `learnerId` et `createdBy` contiennent le claim `sub` de Keycloak (aucun mot de passe ici).
- Les contraintes d'unicité (`UserBadge`, `Progress`) empêchent les doublons même en cas de requêtes simultanées.

**Test** : démarrer l'application ; dans la console H2, les 9 tables existent.

**Commit** : `feat(model): add Quiz, Question, AnswerOption, Attempt, Badge, UserBadge, Progress`

# Étape 4 · Les repositories

**Fichiers** : package `repository/`, une interface par entité qui étend `JpaRepository<Entité, Long>`.

```java
public interface AttemptRepository extends JpaRepository<Attempt, Long> {
    long countByQuizIdAndLearnerId(Long quizId, String learnerId);
    boolean existsByQuizId(Long quizId);
    Page<Attempt> findByLearnerIdOrderByTakenAtDesc(String learnerId, Pageable pageable);
}
```

**À comprendre** : Spring Data **génère la requête à partir du nom de la méthode** (`countByQuizIdAndLearnerId` → `where quiz.id = ? and learnerId = ?`). Pour la recherche de quiz avec filtres facultatifs, on écrit une requête JPQL avec `(:skillId is null or q.skillId = :skillId)`.

**Commit** : `feat(repository): add Spring Data repositories`

# Étape 5 · Les DTO et la validation

**Fichiers** : package `dto/`, des `record` Java.

- Requêtes : `QuizRequest`, `QuestionRequest`, `AttemptRequest`, `BadgeRequest` (avec `@NotBlank`, `@Size`, `@Min`, `@Max`, `@NotNull`).
- Réponses : `QuizResponse` (avec les bonnes réponses), `QuizTakeResponse` (**sans** les bonnes réponses), `AttemptResponse`, `BadgeResponse`, `ProgressResponse`, `PageResponse`.

**À comprendre** : on n'expose jamais l'entité directement. Deux vues du même quiz sont nécessaires : si l'apprenant recevait `correct`, il pourrait tricher. Les messages de validation sont écrits en français : ils s'affichent tels quels dans le front.

**Commit** : `feat(dto): add request/response records with validation`

# Étape 6 · La gestion des erreurs

**Fichiers** : package `exception/` : `ResourceNotFoundException` (404), `BusinessRuleException` (409), `ForbiddenException` (403), `InvalidDataException` (400), `DuplicateResourceException` (409) et `ApiExceptionHandler`.

**À comprendre** : `@RestControllerAdvice` attrape toutes les exceptions et les transforme en **Problem Details** (RFC 7807), avec la propriété `errors` = `{champ: message}` pour les erreurs de saisie. Le front affiche le message sous le bon champ.

| Situation | Code |
|---|---|
| JSON invalide, champ manquant, paramètre hors limites | 400 |
| Pas d'en-tête `X-User-Id` | 401 |
| Pas le créateur / pas ADMIN | 403 |
| Quiz, question, badge introuvable | 404 |
| Quiz non publié, limite de tentatives, doublon | 409 |

**Commit** : `feat(exception): Problem Details error handling`

# Étape 7 · Le service des quiz (CRUD + règles)

**Fichier** : `service/QuizService.java`, avec `Mappers` (entité vers DTO).

Méthodes : `create`, `get`, `getForTake`, `search`, `update`, `delete`, `publish`, `archive`, `addQuestion`, `updateQuestion`, `deleteQuestion`.

Règles codées dans le service (c'est là qu'on explique la « fonctionnalité » du microservice) :

1. Seul le **créateur** (ou un ADMIN) modifie un quiz → sinon 403.
2. Un quiz n'est modifiable qu'en **DRAFT** → sinon 409.
3. On ne publie pas un quiz sans question → 409.
4. Une question a **au moins une bonne et une mauvaise** réponse → 400.
5. On ne supprime pas un quiz déjà passé : on l'**archive** → 409.

**À comprendre** : `@Transactional` ouvre une transaction ; la conversion en DTO se fait **dans** la méthode car les listes (`questions`, `options`) sont chargées à la demande.

**Commit** : `feat(service): quiz and question CRUD with business rules`

# Étape 8 · Les controllers (API REST)

**Fichiers** : `QuizController`, `QuestionController` (puis les autres aux étapes suivantes).

```java
@PostMapping
public ResponseEntity<QuizResponse> create(
        @RequestHeader(Auth.USER_ID) String userId,
        @Valid @RequestBody QuizRequest request) {
    QuizResponse created = service.create(request, userId);
    URI location = ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}").buildAndExpand(created.id()).toUri();
    return ResponseEntity.created(location).body(created);   // 201 + en-tête Location
}
```

**À comprendre** :

- `@Valid` déclenche la validation du DTO (sinon 400).
- `@RequestHeader("X-User-Id")` : derrière la Gateway, c'est elle qui valide le JWT Keycloak et transmet `sub` et les rôles. Ici on les envoie à la main.
- Codes : 201 création (avec `Location`), 200 lecture/modification, 204 suppression.

**Commit** : `feat(controller): quiz and question REST endpoints`

# Étape 9 · Tester le CRUD à la main

Ouvrir Swagger : http://localhost:8081/swagger-ui.html (renseigner l'en-tête `X-User-Id`), ou utiliser curl :

```bash
H='Content-Type: application/json'
curl -s -X POST localhost:8081/api/quizzes -H "$H" -H 'X-User-Id: formateur1' \
  -d '{"skillId":10,"title":"Quiz Java","passingScore":70}'
curl -s -X POST localhost:8081/api/quizzes/1/questions -H "$H" -H 'X-User-Id: formateur1' \
  -d '{"content":"Que signifie JVM ?","points":1,"options":[{"label":"Java Virtual Machine","correct":true},{"label":"Java Visual Mode","correct":false}]}'
curl -s -X PATCH localhost:8081/api/quizzes/1/publish -H 'X-User-Id: formateur1'
curl -s localhost:8081/api/quizzes/1/take
```

Essayer aussi les erreurs : titre vide (400), un autre utilisateur qui modifie (403), publier deux fois (409), id inconnu (404).

# Étape 10 · La correction automatique et le passage d'un quiz

**Fichiers** : `util/ScoreCalculator.java`, `service/AttemptService.java`, `controller/AttemptController.java`, `integration/ExchangeGateway.java` + `NoopExchangeGateway`, `integration/SkillGateway.java` + `NoopSkillGateway`.

`ScoreCalculator` est une classe **pure** (sans Spring) : une question est juste si les options choisies sont **exactement** les bonnes options ; `score = points obtenus / points totaux × 100`.

`AttemptService.submit` suit toujours le même fil :

1. **Contrôles** : quiz publié, moins de 3 tentatives, échange terminé (via `ExchangeGateway`).
2. **Correction** : `ScoreCalculator.compute(...)`.
3. **Enregistrement** de la tentative et des réponses.
4. **Progression** : tentatives + 1, meilleur score ; si score ≥ seuil, statut `VALIDATED`.
5. **Badge** : le plus élevé dont le seuil est atteint (BRONZE 70, SILVER 85, GOLD 95), une seule fois par compétence.
6. **Événements** `assessment.passed` et `badge.awarded`.

**À comprendre** : `ExchangeGateway` (vers exchange-service) et `SkillGateway` (vers skill-service, utilisé à la création d'un quiz) sont des interfaces : aujourd'hui les versions `Noop...` acceptent tout (mode autonome) ; à l'étape d'intégration, on les remplace par des clients OpenFeign, **sans toucher aux services**.

**Test** :

```bash
curl -s -X POST localhost:8081/api/quizzes/1/attempts -H 'Content-Type: application/json' \
  -H 'X-User-Id: apprenant1' \
  -d '{"exchangeId":1,"answers":[{"questionId":1,"selectedOptionIds":[1]}]}'
```

Réponse attendue : `score: 100`, `passed: true`, `skillValidated: true`, `badge.code: GOLD`.

**Commit** : `feat(attempt): automatic MCQ correction, score, validation and badge`

# Étape 11 · Badges et progression

**Fichiers** : `BadgeService`, `BadgeController`, `ProgressService`, `ProgressController`, `config/DataInitializer` (badges BRONZE/SILVER/GOLD créés au démarrage).

- `GET /api/badges` (catalogue), `GET /api/badges/me` (mes badges), `POST/PUT/DELETE /api/badges` réservés au rôle **ADMIN** (en-tête `X-User-Roles: ADMIN`).
- `GET /api/progress/me` : une ligne par compétence (meilleur score, tentatives, statut).

**Commit** : `feat(badge): badge catalogue, user badges and progress tracking`

# Étape 12 · Les événements

**Fichiers** : `event/LearningEvent`, `event/LearningEventLogger`.

Le service publie un événement Spring (`ApplicationEventPublisher`). Le listener est marqué `@TransactionalEventListener(phase = AFTER_COMMIT)` : l'événement n'est émis **qu'après** l'enregistrement réel en base (on ne prévient jamais les autres services pour une donnée annulée).

Pour l'instant, le listener écrit dans les logs. L'étape d'intégration RabbitMQ (plus bas) le remplace par un envoi sur l'exchange `skillswap.events`.

**Commit** : `feat(event): publish assessment.passed and badge.awarded after commit`

# Étape 13 · Les tests automatiques

**Fichiers** : `ScoreCalculatorTest` (6 tests unitaires purs) et `LearningApiTests` (13 tests d'API avec `MockMvc`).

```bash
mvn test
```

Ils couvrent : parcours complet (créer, publier, passer, badge, progression), tentative ratée, limite de 3 tentatives, validation 400, 401, 403, 404, 409, pagination.

**À comprendre** : un test unitaire vérifie une règle seule (le calcul du score) ; un test d'API vérifie la chaîne complète contrôleur → service → base.

**Commit** : `test: unit tests for scoring and API tests for the full flow`

# Étape 14 · Documenter et conteneuriser

- `README.md` du service (endpoints, règles, scénario curl).
- `Dockerfile` (image `eclipse-temurin:17-jre`, port 8081).
- Dans le Compose du groupe, ajouter le service `learning-service` (port 8081).

**Commit** : `docs: README and Dockerfile for learning-service`

# Étape 15 · Intégration avec le reste du projet (plus tard)

À faire quand les autres services sont prêts, dans cet ordre :

1. **Eureka** : ajouter `spring-cloud-starter-netflix-eureka-client` et `eureka.client.service-url.defaultZone=http://localhost:8761/eureka`.
2. **Config Server** (optionnel) : `spring-cloud-starter-config`.
3. **Gateway** : route `lb://LEARNING-SERVICE` pour `/api/quizzes/**`, `/api/questions/**`, `/api/attempts/**`, `/api/badges/**`, `/api/progress/**` ; la Gateway valide le JWT et ajoute `X-User-Id` (claim `sub`) et `X-User-Roles`.
4. **exchange-service et skill-service** : écrire `ExchangeClient` et `SkillClient` (OpenFeign) + `FeignExchangeGateway` et `FeignSkillGateway`, puis mettre `learning.exchange.verify=true` et `learning.skill.verify=true`. Timeout 2 s et circuit breaker Resilience4j (503 si exchange-service est indisponible).
5. **RabbitMQ** : dépendance `spring-boot-starter-amqp`, déclarer le `TopicExchange` `skillswap.events`, remplacer `LearningEventLogger` par un listener qui fait `rabbitTemplate.convertAndSend("skillswap.events", event.routingKey(), event)`. Chaque message porte son `eventId` pour l'idempotence des consommateurs.
6. **Sécurité** : activer `spring-boot-starter-oauth2-resource-server` si l'équipe décide de valider aussi le JWT dans le service (défense en profondeur).

# Impacts sur les autres membres du groupe

Le user-service disparaît, donc à annoncer à l'équipe :

- Les événements `user.registered` et `user.deleted` ne sont **plus produits**. Le portefeuille de crédits (credit-service) ne peut donc plus se créer à l'inscription : il faut le créer au premier accès, ou lire les événements Keycloak.
- exchange-service ne vérifie plus l'existence du destinataire via un `UserClient` : il se contente de l'identifiant Keycloak.
- skill-service, recommendation-service et notification-service ne consomment plus `user.deleted` / `user.registered`.
- Nouveaux événements à consommer : `assessment.passed` (notification-service, skill-service) et `badge.awarded` (notification-service).
- La Gateway : remplacer la route `/api/users/**` par les routes du learning-service.

# Comment présenter le service devant l'enseignante

1. **Problème** : on sait qu'un échange a eu lieu, pas qu'une compétence a été acquise.
2. **Solution** : un quiz après l'échange, corrigé automatiquement ; au-dessus du seuil, la compétence est validée et un badge est attribué.
3. **Ce que ce n'est pas** : un simple CRUD. Il y a un processus (DRAFT, PUBLISHED, ARCHIVED), des règles (seuil, 3 tentatives, un badge par compétence) et un calcul.
4. **Distinction avec review-service** : review-service évalue le **formateur** (note de 1 à 5) ; learning-service évalue l'**apprenant** (score au quiz).
5. **Interactions** : synchrone vers exchange-service (l'échange est terminé et l'apprenant y participe) ; asynchrone `assessment.passed` et `badge.awarded` vers notification-service et skill-service.
