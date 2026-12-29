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
| Accès (via la Gateway) | `/api/quizzes/**`, `/api/questions/**`, `/api/attempts/**`, `/api/badges/**`, `/api/progress/**`, `/api/certificates/**` |

## Lancer

```bash
mvn test              # 54 tests (6 unitaires, 2 RabbitMQ, 9 exchange-service, 3 skill-service, 4 JWT, 26 d'API, 4 OpenAPI)
mvn spring-boot:run   # http://localhost:8081
```

- Swagger : http://localhost:8081/swagger-ui.html
- Console H2 : http://localhost:8081/h2-console (JDBC URL `jdbc:h2:mem:learningdb`, utilisateur `sa`, mot de passe vide)

## Eureka et API Gateway

| Module | Port | Rôle |
|---|---|---|
| Keycloak (realm `skillswap`) | 8180 | Émet les JWT (même realm et même port que les autres services du groupe) |
| `learning-config-server` | 8888 | Configuration centralisée (`@EnableConfigServer`, profil `native`, dossier `learning-config-repo`) |
| `learning-eureka-server` | 8761 | Serveur de découverte (`@EnableEurekaServer`) |
| `learning-service` | 8081 (+ 8091) | Client Eureka, nom `LEARNING-SERVICE` |
| `learning-api-gateway` | 8090 | Point d'entrée unique, sécurisé par Keycloak : `/api/**` vers `lb://LEARNING-SERVICE` |

Ordre de lancement : Keycloak, `learning-config-server`, `learning-eureka-server`, puis `learning-service` (une ou deux instances), puis `learning-api-gateway`.

La Gateway refuse de démarrer sans le Config Server (ses routes et l'adresse de Keycloak sont dans `learning-config-repo/learning-api-gateway.properties`). learning-service démarre quand même (`optional:configserver:`) avec les valeurs par défaut du code.

```bash
# 2e instance de learning-service
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8091
# appel via la Gateway (répartition de charge entre 8081 et 8091), avec un token Keycloak
curl http://localhost:8090/api/badges -H "Authorization: Bearer $TOKEN"
```

Dashboard Eureka (http://localhost:8761) : `LEARNING-SERVICE` en 2 instances (8081 et 8091) et `LEARNING-API-GATEWAY` (8090).

![Instances enregistrées dans Eureka](docs/images/eureka-dashboard-instances.png)

![Statut du serveur Eureka](docs/images/eureka-dashboard-status.png)

### Changer la configuration sans redémarrer

Exemple avec la limite de tentatives, sans arrêter learning-service :

1. dans `learning-config-repo/learning-service.properties`, remplacer `learning.attempts.max-per-quiz=3` par `5` ;
2. demander au service de relire sa configuration :

```bash
curl -X POST http://localhost:8081/actuator/refresh
# ["learning.attempts.max-per-quiz"] : les propriétés qui ont changé
```

La limite est lue dans `AttemptRules`, un bean `@RefreshScope` recréé après le refresh. Le refresh ne concerne que l'instance appelée : avec deux instances, il faut appeler 8081 puis 8091 (Spring Cloud Bus permettrait de le faire en une fois). Les propriétés utilisées au démarrage (base de données, `learning.exchange.verify`, `learning.rabbitmq.enabled`) demandent toujours un redémarrage.

## Sécurité Keycloak

learning-service vérifie lui-même le JWT (`JwtUserFilter`) et en tire l'utilisateur et ses rôles. Il fonctionne donc derrière `learning-api-gateway` comme derrière la Gateway commune `ApiGatewayE`, et un client ne peut pas falsifier `X-User-Id`.

La Gateway est un **OAuth2 Resource Server** (`SecurityConfig`) : toute requête vers `/api/**` doit porter `Authorization: Bearer <JWT>` signé par le realm `skillswap`, sinon **401**. Seuls `/actuator/health`, `/actuator/info` et `/eureka/**` sont publics.

### Lancer Keycloak avec le realm

Le fichier [`../learning-keycloak/skillswap-realm.json`](../learning-keycloak/skillswap-realm.json) crée le realm `skillswap` : rôles `USER` et `ADMIN`, client confidentiel `gateway`, clients publics `skillswap-swagger` (Swagger, PKCE) et `skillswap-frontend` (Angular, PKCE), et deux comptes de test (`learner` = USER, `teacher` = ADMIN). Les mots de passe et le secret du client sont dans ce fichier (valeurs de développement uniquement).

```bash
# dans le dossier de Keycloak 26
mkdir data\import
copy <chemin>\Backend\learning-keycloak\skillswap-realm.json data\import\
bin\kc.bat start-dev --http-port=8180 --import-realm
```

Si le realm `skillswap` existe déjà, `--import-realm` l'ignore. Pour le remplacer par le contenu du fichier (Keycloak arrêté) :

```bash
bin\kc.bat import --file data\import\skillswap-realm.json --override true
```

### Obtenir un token (Postman : Authorization > OAuth 2.0)

| Champ | Valeur |
|---|---|
| Access Token URL | `http://localhost:8180/realms/skillswap/protocol/openid-connect/token` |
| Client ID | `gateway` |
| Client Secret | `clients[0].secret` du fichier realm (ou Keycloak > Clients > gateway > Credentials) |
| Grant type | `Client Credentials` (compte technique) ou `Password Credentials` avec `learner` / `teacher` |
| Client Authentication | Send as Basic Auth header |

### Swagger avec Keycloak

Ouvrir Swagger **à travers la Gateway** : http://localhost:8090/swagger-ui.html

Deux façons de se connecter dans **Authorize** (comptes de test : `learner` = USER, `teacher` = ADMIN, mot de passe `123`) :

- **Flow password** (le plus simple, sans fenêtre) : saisir username et password, *Client credentials location* = `Request body`, cocher `openid`, puis **Authorize**.
- **Flow authorizationCode with PKCE** : cocher `openid`, puis **Authorize** ; la page de connexion Keycloak s'ouvre dans une fenêtre (bloqueur de pop-up désactivé pour localhost).

Ensuite, garder le serveur `http://localhost:8090 - API Gateway` et faire **Try it out** : Swagger ajoute le token à chaque appel.

Les champs `X-User-Id` / `X-User-Roles` restent vides : la Gateway les remplit à partir du token. Ils ne servent que pour le serveur `http://localhost:8081` (appel direct, sans token).

### Identité transmise à learning-service

La Gateway (`UserHeadersFilter`) retire les en-têtes envoyés par le client et les remplace par ceux du token :

- `X-User-Id` : claim `sub` du JWT (obligatoire sauf pour la lecture publique, sinon **401**)
- `X-User-Roles` : `realm_access.roles`, séparés par des virgules (`USER`, `ADMIN`)

Un client ne peut donc pas se faire passer pour un autre utilisateur ni s'ajouter le rôle `ADMIN`. En appel direct sur le port 8081 (Swagger, tests), on envoie encore ces en-têtes à la main.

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
| GET | `/api/badges/{id}` | Un badge du catalogue | 200, 404 |
| GET | `/api/badges/me` | Mes badges | 200, 401 |
| POST / PUT / DELETE | `/api/badges[/{id}]` | Gérer les badges (ADMIN) | 201/200/204, 400, 401, 403, 404, 409 |
| POST | `/api/certificates` | Demander un certificat `{"attemptId": …}` | 201, 400, 401, 403, 404, 409 |
| GET | `/api/certificates` | Tous les certificats (ADMIN) | 200, 401, 403 |
| GET | `/api/certificates/{id}` | Un certificat (propriétaire ou ADMIN) | 200, 401, 403, 404 |
| GET | `/api/certificates/me` | Mes certificats (valides et révoqués) | 200, 401 |
| GET | `/api/certificates/verify/{code}` | Vérification publique, sans token | 200, 404 |
| PATCH | `/api/certificates/{id}/revoke` | Révoquer `{"reason": …}` (ADMIN) | 200, 400, 401, 403, 404, 409 |

### Documentation OpenAPI

- Via la Gateway : http://localhost:8090/swagger-ui.html
- Chaque opération a un résumé, ses codes de retour et un exemple. Les réponses d'erreur (400, 401, 403, 404, 409) sont définies une seule fois dans `OpenApiConfig`, au format Problem Details.
- **Authorize** : connexion Keycloak, ou jeton `bearer` collé à la main.
- `OpenApiDocTests` fait échouer le build si une opération n'est plus documentée.

## Règles métier

- Un quiz est modifiable seulement en `DRAFT` ; il n'est passable qu'une fois `PUBLISHED`.
- Une question a 2 à 6 options, au moins une bonne et une mauvaise réponse.
- Une question est juste si les options choisies sont exactement les bonnes options.
- Score = points obtenus / points totaux × 100 (arrondi). Réussite si score ≥ seuil du quiz.
- 3 tentatives maximum par quiz et par apprenant (`learning.attempts.max-per-quiz`, modifiable sans redémarrage : voir « Changer la configuration sans redémarrer »).
- Le badge attribué est le plus élevé dont le seuil est atteint (BRONZE 70, SILVER 85, GOLD 95), une seule fois par compétence.

## Certificat de compétence

L'apprenant demande un certificat à partir d'une **tentative réussie liée à un échange**. learning-service vérifie, dans l'ordre :

| # | Vérification | Où | Refus |
|---|---|---|---|
| 1 | La tentative existe et appartient à l'apprenant | local | 404 / 403 |
| 2 | La tentative est réussie (score ≥ seuil du quiz) | local | 409 |
| 3 | Pas déjà de certificat `VALID` pour cette compétence | local | 409 |
| 4 | La tentative est liée à un échange (`exchangeId`) | local | 409 |
| 5 | L'échange est terminé, porte sur la compétence du quiz et l'utilisateur en est l'apprenant (le formateur ne peut pas se certifier) | **exchange-service** (`ExchangeGateway`) | 409 |
| 6 | L'apprenant a laissé un avis sur la séance | **review-service** (`ReviewGateway`) | 409 |
| 7 | La compétence existe, son nom va sur le certificat | **skill-service** (`SkillGateway`) | 404 |

Le certificat reçoit un code public (`LRN-2026-7K3QXA`), le score et le badge correspondant. N'importe qui peut le vérifier avec `GET /api/certificates/verify/{code}` sans token (la Gateway laisse passer ce seul chemin) ; la réponse ne contient pas l'identifiant de l'apprenant.

Un certificat est révoqué par un ADMIN, ou automatiquement quand skill-service publie `userskill.deleted` (la compétence est retirée du profil). Après révocation, l'apprenant peut en redemander un.

Chaque appel sortant est une interface (port) avec deux implémentations, choisies par une propriété du Config Server :

| Appel | `…verify=false` (par défaut) | `…verify=true` |
|---|---|---|
| 5 exchange-service | `NoopExchangeGateway` (accepte) | `FeignExchangeGateway` : OpenFeign + Resilience4j, **prêt** |
| 6 review-service | `NoopReviewGateway` (accepte) | à ajouter quand review-service exposera l'endpoint |
| 7 skill-service | `NoopSkillGateway` (accepte) | `FeignSkillGateway` : OpenFeign + Resilience4j, **prêt** (skill-service en panne : nom générique) |

### Intégration avec exchange-service

Activer : `learning.exchange.verify=true` et `learning.skill.verify=true` dans `learning-config-repo/learning-service.properties`, puis redémarrer learning-service. Aucun changement dans `CertificateService`.

- `ExchangeClient` (`@FeignClient(name = "exchange-service")`) appelle `GET /api/exchanges/{id}` ; l'adresse est trouvée par Eureka et le load balancer.
- Le token de l'apprenant (`Authorization`) est transmis, car exchange-service lit l'utilisateur dans le JWT.
- Accepté si `status = COMPLETED`, que `skillId` est la compétence du quiz et que le `sub` de l'utilisateur est `requesterKeycloakId` (l'apprenant). Le formateur (`receiverKeycloakId`) est refusé.
- 403 / 404 de exchange-service : refus (409), sans compter comme panne pour le circuit breaker.
- Panne, timeout (4 s) ou circuit ouvert : fallback **refus**. On ne délivre jamais un certificat sans vérification.
- Tests : `FeignExchangeGatewayTest` (9 tests, client simulé, vrai circuit breaker).

## Événements (publiés après le commit)

| Routing key | Quand | Consommateurs prévus |
|---|---|---|
| `assessment.passed` | Tentative réussie | skill-service (compétence validée) |
| `badge.awarded` | Nouveau badge obtenu | skill-service (badge affiché sur la compétence) |
| `certificate.issued` | Certificat délivré | skill-service (compétence certifiée), review-service / forum (badge « certifié ») |
| `certificate.revoked` | Certificat révoqué (ADMIN ou compétence retirée) | les mêmes, pour retirer la mention |

Corps JSON à plat : `eventId`, `occurredAt`, puis les champs métier. Exemple pour `certificate.issued` :

```json
{"eventId":"…","occurredAt":"2026-12-13T21:01:38Z","certificateCode":"LRN-2026-VGK2LA","learnerId":"<sub Keycloak>","skillId":42,"exchangeId":7,"score":100,"badge":"GOLD","issuedAt":"2026-12-13T21:01:37Z"}
```

**Événement consommé** : `userskill.deleted` (publié par skill-service sur `skillswap.events`), file `learning.userskill.deleted.queue`. learning-service lit `userId` et `skillId` et révoque les certificats valides correspondants (idempotent : un message reçu deux fois ne change rien de plus).

**RabbitMQ** : désactivé par défaut (`learning.rabbitmq.enabled=false` dans `learning-config-repo/learning-service.properties`) ; les événements sont alors seulement écrits dans les logs (`LearningEventLogger`). Avec RabbitMQ lancé sur 5672, mettre `learning.rabbitmq.enabled=true` : `RabbitEventPublisher` envoie chaque événement après le commit et `UserSkillDeletedListener` écoute la file. Si le broker est arrêté, l'erreur est journalisée sans annuler l'opération de l'utilisateur.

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
# 4. certificat (tentative 1, liée à l'échange 1), puis vérification publique avec le code reçu
curl -s -X POST localhost:8081/api/certificates -H "$H" -H 'X-User-Id: apprenant1' -d '{"attemptId":1}'
curl -s localhost:8081/api/certificates/verify/LRN-2026-XXXXXX
```

## Interface Angular

Le frontend commun du groupe est dans [`../../Frontend`](../../Frontend) (navbar, design system et connexion Keycloak partagés). Les écrans de ce module sont dans `Frontend/src/app/features/learning/`.

| Route | Accès | Contenu |
|---|---|---|
| `/apprentissage` | connecté | quiz publiés, passage d'un quiz, progression, tentatives, badges, certificats, téléchargement PDF et partage LinkedIn |
| `/apprentissage`, onglet Gestion | `ADMIN` | quiz et questions, publication, archivage, badges, révocation des certificats |
| `/certificat` et `/certificat/:code` | public | vérification d'un certificat |

```bash
# Keycloak, Config Server, Eureka, learning-service et la Gateway (8090) doivent tourner
cd Frontend
npm install
npm start        # http://localhost:4200
npm test -- --watch=false
```

Le client Keycloak `skillswap-frontend` est dans `learning-keycloak/skillswap-realm.json`. Les noms de compétences et la liste des échanges terminés viennent de skill-service et d'exchange-service ; s'ils ne répondent pas, l'interface affiche ou demande le numéro.

## Kubernetes

Le dossier [`k8s/`](k8s) déploie le service sur un cluster (KillerCoda, kind...) avec sa base PostgreSQL :

| Fichier | Contenu |
|---|---|
| `postgres.yaml` | base `learningdb`, volume persistant, Service interne |
| `learning-service.yaml` | Deployment (sondes de santé, limites de ressources), Service `NodePort` 30081 |
| `demo.sh` | construction de l'image, déploiement et scénario de démonstration |

```bash
bash k8s/demo.sh tout        # tout le scénario, ou étape par étape :
bash k8s/demo.sh image       # construire l'image et la charger dans le cluster
bash k8s/demo.sh deployer    # base + service, puis 2 instances
bash k8s/demo.sh charge      # répartition de charge entre les 2 instances
bash k8s/demo.sh panne       # supprimer une instance pendant que des requêtes arrivent
bash k8s/demo.sh base        # supprimer le pod PostgreSQL : les données restent
bash k8s/demo.sh nettoyer    # tout supprimer
```

- Avec H2 en mémoire, chaque instance aurait ses propres données : ici les instances partagent PostgreSQL. Sans Kubernetes, H2 reste la base par défaut.
- Dans ce déploiement, le Service Kubernetes remplace Eureka et `lb://`. La Gateway et Keycloak ne sont pas déployés : l'identité est envoyée avec l'en-tête `X-User-Id`, comme en appel direct.
- Le mot de passe de la base est généré au déploiement et gardé dans un Secret, il n'est pas dans le dépôt.

## Monitoring (Prometheus et Grafana)

learning-service expose ses métriques sur `/actuator/prometheus` (Micrometer). Prometheus les lit toutes les 5 secondes et garde l'historique, Grafana les affiche.

```bash
cd Backend/learning-service/monitoring
docker compose up --build -d   # learning-service, Prometheus, Grafana
bash trafic.sh                 # quiz, tentatives réussies et échouées, panne d'exchange-service
```

- Grafana : http://localhost:3000 (`admin` / `admin`), dashboard « SkillSwap - Learning Service (MS1) »
- Prometheus : http://localhost:9090 (Status > Targets : `learning-service` doit être UP)

| Métrique métier | Type | Sens |
|---|---|---|
| `learning_attempts_total{result="passed\|failed"}` | counter | tentatives de quiz |
| `learning_badges_awarded_total` | counter | badges attribués |
| `learning_certificates_issued_total`, `learning_certificates_revoked_total` | counter | certificats délivrés, révoqués |
| `learning_quizzes_published`, `learning_certificates_valid` | gauge | valeur actuelle dans la base |
| `resilience4j_circuitbreaker_state{name="exchange-service"}` | gauge | état du circuit breaker (fourni par Resilience4j) |

Les métriques techniques (requêtes HTTP, temps de réponse, mémoire JVM, CPU) sont fournies par Spring Boot.

## Intégration continue (GitHub Actions)

[`learning-service-ci.yml`](../../.github/workflows/learning-service-ci.yml) se lance à chaque push ou pull request qui modifie ce module :

1. **tests** : compilation et tests Maven avec Java 17, rapports gardés 7 jours ;
2. **docker** (seulement si les tests passent) : construction de l'image, démarrage du conteneur, puis vérification de `/actuator/health`, de la documentation OpenAPI et du 401 sans identité ;
3. **kubernetes** (seulement si les tests passent) : création d'un cluster temporaire (kind) et exécution de `k8s/demo.sh tout` ;
4. **monitoring** (seulement si les tests passent) : démarrage de `monitoring/docker-compose.yml`, trafic, puis vérification des valeurs dans Prometheus et du dashboard dans Grafana.

## Docker

Tout le module learning (Keycloak, RabbitMQ, Config Server, Eureka, learning-service, Gateway) démarre avec une commande. Il faut Docker Desktop, pas besoin de lancer Maven avant : chaque `Dockerfile` compile le module (build multi-étapes Maven puis JRE 17).

```bash
cd Backend/learning-docker
docker compose up --build
```

| Conteneur | Port | Remarque |
|---|---|---|
| `keycloak` | 8180 | importe `learning-keycloak/skillswap-realm.json` (comptes `learner` / `teacher`) |
| `rabbitmq` | 5673, 15673 | console http://localhost:15673 (`guest` / `guest`) ; ports décalés pour ne pas gêner un RabbitMQ installé sur Windows (dans Docker : `rabbitmq:5672`) |
| `config-server` | 8888 | `learning-config-repo` est monté dans le conteneur |
| `eureka` | 8761 | |
| `learning-service` | 8081 | |
| `learning-api-gateway` | 8090 | Swagger : http://localhost:8090/swagger-ui.html |

Les 6 conteneurs du module dans Docker Desktop :

![Conteneurs du module learning dans Docker Desktop](docs/images/docker-desktop-containers.png)

Eureka dans Docker : les instances sont enregistrées avec le nom de leur conteneur (`learning-service:8081`, `learning-api-gateway:8090`).

![Eureka dans Docker](docs/images/docker-eureka.png)

RabbitMQ (http://localhost:15673) : l'exchange `skillswap.events` reçoit les événements publiés par learning-service et route `userskill.deleted` vers la file du service.

![Exchange skillswap.events dans RabbitMQ](docs/images/docker-rabbitmq-exchange.png)

La file `learning.userskill.deleted.queue` a 1 consommateur (learning-service) ; le pic « Consumer ack » est un `userskill.deleted` reçu, qui a révoqué le certificat correspondant.

![File learning.userskill.deleted.queue dans RabbitMQ](docs/images/docker-rabbitmq-queue.png)

Swagger servi par la Gateway du conteneur (http://localhost:8090/swagger-ui.html), bouton **Authorize** relié au Keycloak du conteneur :

![Swagger à travers la Gateway dans Docker](docs/images/docker-swagger.png)

L'ordre de démarrage est garanti par les `healthcheck` et `depends_on`. Les fichiers de `learning-config-repo` gardent `localhost` comme valeur par défaut (`${EUREKA_URL:http://localhost:8761/eureka}`) ; dans Docker, les variables d'environnement du `docker-compose.yml` les remplacent par le nom du conteneur. Le même code tourne donc avec ou sans Docker.

Keycloak dans Docker : les tokens portent `iss = http://localhost:8180/...` (adresse vue par le navigateur, `KC_HOSTNAME`), et la Gateway télécharge les clés publiques par `http://keycloak:8180` (`KEYCLOAK_JWK_SET_URI`).

À l'intégration du groupe, on ne garde qu'un seul Eureka, une seule Gateway et un seul Keycloak : le bloc `learning-service` se copie dans le compose commun en changeant seulement les variables d'environnement.

## Structure

```
src/main/java/tn/esprit/skillswap/learning
├── model/        Quiz, Question, AnswerOption, Attempt, AttemptAnswer, Badge, UserBadge, Progress, Certificate
├── repository/   interfaces Spring Data JPA
├── dto/          records de requête et de réponse (validation)
├── service/      QuizService, AttemptService, BadgeService, ProgressService, CertificateService
├── controller/   Quiz, Question, Attempt, Badge, Progress, Certificate
├── exception/    erreurs métier + ApiExceptionHandler (Problem Details)
├── event/        LearningEvent + LearningEventLogger, AttemptRecorded
├── metrics/      LearningMetrics (métriques métier pour Prometheus)
├── integration/  ExchangeGateway, SkillGateway, ReviewGateway (appels synchrones sortants), ExchangeClient + FeignExchangeGateway (OpenFeign)
├── messaging/    RabbitMQ : publication des événements, écoute de userskill.deleted
├── util/         ScoreCalculator, Auth
└── config/       CORS, badges par défaut
```
