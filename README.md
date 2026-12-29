# SkillSwap — Plateforme d'Échange de Compétences par Crédits-Temps

Mini-projet du module **Applications Web Distribuées (MT-41)** · **ESPRIT** · Classe **4DAS6 – Groupe 5** · Année universitaire 2026-2027

> **Version finale (Validation 2) : branche `main`, tag `v2.0`** — intégration réalisée sur la branche `integration-feriel-molka-amal-emna`, puis fusionnée dans `main`.
> Intégration complète des **7 microservices métier** (`learning-service`, `skill-service`, `exchange-service`, `credit-service`, `review-service`, `forum-service`, `recommendation-service`) et du **Frontend Angular 21** derrière **`ApiGatewayE` (`:8090`)**, **`discovery-service` / Eureka (`:8761`)**, **Keycloak OAuth2/JWT (`:8180`, realm `skillswap`)** et **RabbitMQ (`skillswap.events`)**, avec **Swagger UI centralisé** et **Docker Compose global**.

---

## 1. Présentation du projet

**SkillSwap** repose sur un système de **crédits-temps** : **1 heure enseignée = 1 crédit gagné**, **1 heure apprise = 1 crédit dépensé** (aucun paiement monétaire).

### Parcours nominal d'un membre
1. Publier ses compétences proposées (`OFFERED`) ou recherchées (`WANTED`) via `skill-service`.
2. Rechercher une compétence dans le catalogue ou chez les autres membres.
3. Demander un échange à un enseignant via `exchange-service`.
4. L'enseignant accepte ou refuse ; les crédits de l'apprenant sont bloqués (*escrow*) via `credit-service`.
5. Une fois la séance terminée, les crédits sont transférés à l'enseignant.

---

## 2. Architecture & Ports de la branche intégrée

```text
Frontend Angular 21 (:4200) / Swagger Unifié (:8090/swagger-ui.html)
         │
         ▼
   ApiGatewayE (:8090)  ◄────────►  Keycloak (:8180 · realm: skillswap)
         │  (routage lb:// + JWT)
         ├──► discovery-service / Eureka (:8761)
         ├──► config-server (:8888, optionnel)
         │
         ├──► MS1 · learning-service       (:8081) ──► H2 + RabbitMQ
         ├──► MS2 · skill-service          (:8082) ──► MySQL (:3306 · skill_db) + RabbitMQ
         ├──► MS3 · exchange-service       (:8083) ──► PostgreSQL (:5432 · skillswap_exchange_db) + RabbitMQ
         ├──► MS4 · credit-service         (:8084) ──► H2 (dev) / MySQL (:3306 · credit_db) + RabbitMQ
         ├──► MS5 · review-service         (:8085) ──► MySQL (:3306 · review_db) + RabbitMQ
         ├──► MS6 · forum-service          (:8086) ──► MySQL (:3306 · forum_db) + RabbitMQ
         └──► MS7 · recommendation-service (:8087) ──► Neo4j (:7687) + RabbitMQ (Python / FastAPI)
```

### Tableau complet des composants & ports

| Composant | Rôle | Port | Base de données / Outil | Responsable | État sur cette branche |
|---|---|---|---|---|---|
| **`discovery-service`** | Serveur Eureka (Service Discovery) | **`8761`** | — | Équipe | ✅ Intégré |
| **`eureka-server`** | Serveur Eureka alternatif *(ne pas lancer en même temps que `discovery-service`)* | **`8761`** | — | Amal Jemli | ✅ Présent |
| **`config-server`** | Configuration centralisée (`native` + `git`) | **`8888`** | — | Amal Jemli | ✅ Intégré (optionnel) |
| **`ApiGatewayE`** | Point d'entrée unique, routage `lb://`, validation JWT, Swagger unifié | **`8090`** | — | Équipe | ✅ Intégré |
| **Keycloak** | Authentification OIDC / JWT (`realm: skillswap`, client `skillswap-swagger`) | **`8180`** | — | Malek Massoudi | ✅ Configuré partout |
| **RabbitMQ** | Bus d'événements asynchrone (`exchange: skillswap.events`) | **`5672`** / **`15672`** | AMQP / Web UI | Molka / Amal | ✅ Actif sur toute la pile |
| **`learning-service`** | Quiz, progression, badges et certificats vérifiables | **`8081`** | **H2** | **Emna Trabelsi** | ✅ Intégré & testé |
| **`skill-service`** | Catalogue, `user-skills`, soft-delete, Cercles 2/3-Way, Market Radar + Rareté, Endorsements/Top Mentors, Doublons/Fusion, `SkillPath`, Fraîcheur offres | **`8082`** | **MySQL** `skill_db` (`:3306`) | **Amal Jemli** | ✅ Intégré & testé (20 tests) |
| **`exchange-service`** | Cycle de vie des échanges et séances de formation | **`8083`** | **PostgreSQL** `skillswap_exchange_db` (`:5432`) | **Feryel Bassem** | ✅ Intégré & testé |
| **`credit-service`** | Portefeuille de crédits-temps (solde, blocage, transfert, remboursement) | **`8084`** | **H2** (`dev`) / **MySQL** `credit_db` | **Molka Khlaifi** | ✅ Intégré & testé |
| **`review-service`** | Avis, notes et publication asynchrone `review.created` / `review.deleted` | **`8085`** | **MySQL** `review_db` (`:3306`) | **Malek Massoudi** | ✅ Intégré & testé |
| **`forum-service`** | Forum Q/R par compétence : sujets, réponses, votes, meilleure réponse, signalements, badge expert | **`8086`** | **MySQL** `forum_db` (`:3306`) | **Wiem Jlassi** | ✅ Intégré & testé |
| **`recommendation-service`** | Service commun de recommandation (filtrage collaboratif + meilleurs enseignants + stats) | **`8087`** | **Neo4j** (`:7687`) · Python/FastAPI | Toute l'équipe *(coord. Amal)* | ✅ Intégré & testé (8 tests pytest) |
| **`Frontend`** | Application Angular 21 (9 pages métier + vérification certificat) | **`4200`** | Angular 21 / Nginx | Feryel & Équipe | ✅ Intégré & testé (152 tests Vitest) |

> **Note périmètre :** Conformément au retour de l'enseignante en validation de conception, `user-service` (identité portée directement par Keycloak) et `notification-service` ont été retirés de l'architecture cible.

---

## 3. Routes exposées via `ApiGatewayE` (`http://localhost:8090`)

| Service cible (Eureka) | Préfixes routés | OpenAPI via Gateway | Sécurité Gateway |
|---|---|---|---|
| `SKILL-SERVICE` (`:8082`) | `/api/skills/**`, `/api/categories/**`, `/api/user-skills/**` | `/skill/v3/api-docs` | `GET /api/categories/**`, `/api/skills`, `/api/skills/{id}`, `/api/skills/{id}/path`, `/api/skills/market-radar` publics ; écritures, `/stats`, `/duplicates`, `/stale-offers` (`ADMIN`) et `/api/user-skills/**` protégés JWT |
| `EXCHANGE-SERVICE` (`:8083`) | `/api/exchanges/**`, `/api/training-sessions/**` | `/exchange/v3/api-docs` | Protégé JWT Keycloak |
| `CREDIT-SERVICE` (`:8084`) | `/api/credits/**` | `/credit/v3/api-docs` | Protégé JWT Keycloak |
| `REVIEW-SERVICE` (`:8085`) | `/api/reviews/**` | `/review/v3/api-docs` | Protégé JWT Keycloak |
| `FORUM-SERVICE` (`:8086`) | `/api/forum/**` | `/forum/v3/api-docs` | `GET /api/forum/topics/**`, `/api/forum/stats` et `/api/forum/rules` publics ; écritures et `/api/forum/admin/**` (`ADMIN`) protégés JWT |
| `LEARNING-SERVICE` (`:8081`) | `/api/quizzes/**`, `/api/questions/**`, `/api/attempts/**`, `/api/progress/**`, `/api/badges/**`, `/api/certificates/**` | `/learning/v3/api-docs` | Protégé JWT Keycloak |
| `RECOMMENDATION-SERVICE` (`:8087`) | `/api/recommendations/**` | `/recommendation/v3/api-docs` | Protégé JWT Keycloak (`USER`/`ADMIN`, `/stats` réservé `ADMIN`) |

**Portail Swagger UI centralisé :** http://localhost:8090/swagger-ui.html
*(Sélectionner le service dans le menu déroulant en haut à droite — `Exchange`, `Credit`, `Skill`, `Learning`, `Recommendation`, `Forum` ou `Review Service` — puis cliquer sur **Authorize** avec Keycloak OAuth2 PKCE.)*

---

## 4. Guide de lancement complet (sur un seul PC)

### Prérequis
* **Java 17** & **Maven 3.9+**
* **MySQL** sur le port **`3306`** (XAMPP / Wamp / MySQL Service) → crée automatiquement `skill_db`
* **PostgreSQL** sur le port **`5432`** (base `skillswap_exchange_db`, user `postgres`)
* **Keycloak** démarré sur le port **`8180`** :
  ```bash
  kc.bat start-dev --http-port=8180
  ```
  * Realm : **`skillswap`**
  * Client Swagger : **`skillswap-swagger`** (PKCE activé)
  * Rôles : **`USER`** / **`ADMIN`**
* **RabbitMQ** sur le port **`5672`** *(optionnel : `skill-service` reste `UP` dans Eureka même si RabbitMQ est arrêté)*

### Variables d'environnement utiles (si mots de passe locaux différents)
* `DB_USERNAME` *(défaut `root` pour `skill-service`)*
* `DB_PASSWORD` *(défaut vide `""` pour `skill-service`, requis par `exchange-service` pour PostgreSQL)*
* `KEYCLOAK_ISSUER_URI` *(défaut `http://localhost:8180/realms/skillswap`)*

### Ordre de démarrage dans IntelliJ IDEA
1. **Bases & Infra externe :** MySQL (`:3306`), PostgreSQL (`:5432`), Keycloak (`:8180`), RabbitMQ (`:5672`).
2. **Eureka :** lancer **`discovery-service`** (`Backend/discovery-service`, port **`8761`**).
   *⚠️ Ne pas lancer `eureka-server` en même temps (même port `8761`).*
3. *(Optionnel)* **Config Server :** lancer **`config-server`** (`Backend/config-server`, port **`8888`**).
4. **API Gateway :** lancer **`ApiGatewayE`** (`Backend/ApiGatewayE`, port **`8090`**).
5. **Microservices métier :**
   * **`skill-service`** (`Backend/skill-service` → `SkillServiceApplication`, port **`8082`**)
   * **`exchange-service`** (`Backend/exchange-service` → `tn.esprit.exchangeservice.Skillswap4das6Application`, port **`8083`**)
   * **`credit-service`** (`Backend/credit-service` → `CreditServiceApplication`, port **`8084`**, profil `dev` H2 par défaut ou `-Dspring-boot.run.profiles=mysql`)
   * **`forum-service`** (`Backend/forum-service` → `ForumServiceApplication`, port **`8086`**, MySQL `forum_db` créée automatiquement ; appelle `skill-service` et `exchange-service` via OpenFeign, écoute `userskill.*`, publie `forum.*`)
   * **`review-service`** (`Backend/review-service` → `ReviewServiceApplication`, port **`8085`**, MySQL `review_db`)
   * **`learning-service`** (`Backend/learning-service` → `LearningServiceApplication`, port **`8081`**, H2)
   * **`recommendation-service`** (`Backend/recommendation-service` → FastAPI + Neo4j, port **`8087`**)

### Lancement complet en une seule commande (Docker Compose global)
La pile complète démarre depuis la racine avec `docker compose up -d --build` ou depuis `Backend/` avec Docker Compose 2.20 ou ultérieur. Le fichier dans Backend inclut la définition commune pour conserver les mêmes services, volumes et chemins de construction. Utiliser un seul point d’entrée.

Un fichier [`docker-compose.yml`](docker-compose.yml) à la racine du dépôt *(placé à la racine afin de construire conjointement `./Backend/*`, `./Frontend` et monter `./infra/`)* orchestre l'ensemble des **18 conteneurs** (MySQL avec [`infra/mysql/init.sql`](infra/mysql/init.sql), PostgreSQL, RabbitMQ, Neo4j, Keycloak avec [`infra/keycloak/skillswap-realm.json`](infra/keycloak/skillswap-realm.json), Eureka, Config Server avec montage live `file:/config`, API Gateway, les 7 microservices métier, le Frontend Angular servi par Nginx, ainsi que **Prometheus** et **Grafana**) :

```powershell
# Démarrer toute la stack (compilation multi-stage automatique)
docker compose up --build -d

# Suivre l'état des conteneurs
docker compose ps

# Arrêter toute la stack (tout en conservant les volumes de données)
docker compose down
```

* **Application Angular** : http://localhost:4200 *(comptes prêts : `amal` / `amal123` en `ADMIN`+`USER`, `learner` / `learner123`, `teacher` / `teacher123`, `molka` / `molka123`)*
* **Swagger unifié Gateway (OAuth2 + Bearer JWT)** : http://localhost:8090/swagger-ui.html
* **Monitoring Grafana & Prometheus** : http://localhost:3000 (`admin`/`admin`, un tableau de bord pré-chargé par service : skill, learning, exchange, credit, review, forum) · http://localhost:9090/targets
* **Eureka** : http://localhost:8761 · **Config Server** : http://localhost:8888 · **Keycloak** : http://localhost:8180 (`admin`/`admin`) · **RabbitMQ** : http://localhost:15672 (`guest`/`guest`) · **Neo4j** : http://localhost:7474 (`neo4j`/`skillswap123`)

---

## 4bis. Valeur ajoutée DevOps, Monitoring, CI/CD, Kubernetes & Cloud (`skill-service` / `learning-service` / `forum-service` / `credit-service` / `exchange-service` / `review-service`)

| Axe | Implémentation | Emplacement |
|---|---|---|
| **Monitoring temps réel** | Micrometer + **Prometheus** (`/actuator/prometheus` + 4 métriques métier custom) + **Grafana** (dashboard pré-provisionné) | [`infra/monitoring/`](infra/monitoring/) · [`docker-compose.yml`](docker-compose.yml) |
| **CI/CD GitHub Actions** | Pipeline 4 jobs verts : tests Maven MySQL 8.4, build & smoke test Docker, `pytest` MS7, validation YAML Kubernetes | [`.github/workflows/skill-service-ci.yml`](.github/workflows/skill-service-ci.yml) · [`.github/workflows/learning-service-ci.yml`](.github/workflows/learning-service-ci.yml) |
| **Orchestration Kubernetes** | `Deployment` 2 replicas (`RollingUpdate`), `readinessProbe`/`livenessProbe`, `Service` NodePort, `HPA` (2→5 pods), ConfigMap/Secret | [`Backend/skill-service/k8s/`](Backend/skill-service/k8s/) · [`Backend/learning-service/k8s/`](Backend/learning-service/k8s/) |
| **Déploiement Cloud Docker** | Stack cloud légère + scripts 1-commande pour **GitHub Codespaces (Azure)**, **KillerCoda** et **AWS EC2** | [`Backend/skill-service/deploy/cloud/`](Backend/skill-service/deploy/cloud/) |
| **Config Server dynamique** | `@EnableConfigServer` + `@EnableDiscoveryClient` + volume `file:/config` + `@RefreshScope` (`/api/skills/welcome` + `POST /actuator/refresh`) | [`Backend/config-server/`](Backend/config-server/) |

**`forum-service` (MS6)**

| Axe | Implémentation | Emplacement |
|---|---|---|
| **Monitoring** | Métriques métier Micrometer (`forum_topics_total`, `forum_answers_total`, `forum_answers_accepted_total`, `forum_reports_total`, jauges `forum_topics_unanswered` et `forum_reports_pending`) + tableau Grafana « Forum SkillSwap » (trafic, latence p95, erreurs, mémoire JVM) | [`infra/monitoring/grafana/dashboards/forum-service.json`](infra/monitoring/grafana/dashboards/forum-service.json) |
| **CI GitHub Actions** | 2 jobs : `mvn verify` (tests API + métriques + refresh) puis build Docker et tests de fumée (health, OpenAPI, `/actuator/prometheus`, `401` sans jeton) | [`.github/workflows/forum-service-ci.yml`](.github/workflows/forum-service-ci.yml) |
| **Déploiement cloud KillerCoda / AWS** | Script 1 commande : MySQL + Config Server + forum-service + Prometheus + Grafana, puis 6 tests de fumée | [`Backend/forum-service/deploy/cloud/`](Backend/forum-service/deploy/cloud/) |
| **Refresh du Config Server** | Règle `forum.rules.min-answer-length` lue par un bean `@RefreshScope`, appliquée aux réponses (400 si trop courte), exposée par `GET /api/forum/rules`, rechargée par `POST /actuator/refresh` sans redémarrage (script `demo-refresh.sh`) | [`config/forum-service.yml`](Backend/config-server/src/main/resources/config/forum-service.yml) |

**`credit-service` (MS4)** — Molka Khlaifi, dans l'ordre de la grille (I5)

| Axe (grille) | Implémentation | Emplacement |
|---|---|---|
| **Déploiement Docker via le cloud** | Stack autonome MySQL + credit-service + Prometheus + Grafana, script 1 commande pour **KillerCoda** (6 tests de fumée) et **AWS EC2** (installe Docker + swap) | [`Backend/credit-service/deploy/cloud/`](Backend/credit-service/deploy/cloud/) |
| **Monitoring Prometheus + Grafana** | Métriques métier Micrometer (portefeuilles par statut, crédits en circulation et bloqués, réservations actives, transferts, remboursements, alertes de solde bas) + tableau Grafana « Credit Service » | [`infra/monitoring/grafana/dashboards/credit-service-dashboard.json`](infra/monitoring/grafana/dashboards/credit-service-dashboard.json) |
| **CI/CD GitHub Actions** | 5 jobs : tests Maven → build Docker et tests de fumée → déploiement cloud rejoué → déploiement **Kubernetes (Kind)** vérifié (2 pods, répartition de charge, auto-réparation, `401`) → **CD** : publication de l'image sur `ghcr.io` | [`.github/workflows/credit-service-ci.yml`](.github/workflows/credit-service-ci.yml) |
| **Kubernetes : orchestration, load balancing, tolérance aux pannes** | `Deployment` 2 réplicas (`RollingUpdate` sans coupure), `Service` NodePort `30084` (répartition de charge), sondes startup/readiness/liveness (auto-réparation), `HPA` 2→5 pods, `PodDisruptionBudget`, MySQL avec volume persistant, script de démo `demo-k8s.sh` | [`Backend/credit-service/k8s/`](Backend/credit-service/k8s/) |
| **Autres : Config Server dynamique + expiration des réservations** | Règles du portefeuille centralisées et **rechargées à chaud** (`CreditRules` en `@RefreshScope`, `POST /actuator/refresh` réservé ADMIN, démo `deploy/demo-refresh.sh`) ; **expiration automatique** des réservations bloquées depuis plus de `credit.hold-expiry-hours` (168 h) : tâche planifiée toutes les 15 min + `POST /api/credits/admin/holds/expire`, métrique `skillswap_credit_holds_expired_total` | [`config/credit-service.yml`](Backend/config-server/src/main/resources/config/credit-service.yml) |

**`exchange-service` (MS3)** — Feryel Bassem

| Axe | Implémentation | Emplacement |
|---|---|---|
| **Monitoring Prometheus + Grafana** | Métriques métier Micrometer : échanges par statut (`skillswap_exchanges`), événements en attente dans l'outbox (`skillswap_outbox_pending`) + tableau Grafana « Exchange Service » | [`infra/monitoring/grafana/dashboards/exchange-service-dashboard.json`](infra/monitoring/grafana/dashboards/exchange-service-dashboard.json) |
| **CI GitHub Actions** | Vérification du Compose, de Prometheus et de Grafana, tests Maven avec PostgreSQL et RabbitMQ temporaires, build de l'image Docker | [`.github/workflows/exchange-service-ci.yml`](.github/workflows/exchange-service-ci.yml) |
| **Config Server + refresh** | Message lu dans le Config Server (`GET /api/exchanges/welcome`), rechargé sans redémarrage par `POST /api/exchanges/admin/refresh` (ADMIN, via la Gateway) | [`config/exchange-service.yml`](Backend/config-server/src/main/resources/config/exchange-service.yml) |

Documentation complète d'exchange-service : [Démonstration et tests](Documentation/DossierTechnique/Exchange.md) · [Postman](Documentation/MS3-Exchange.postman_collection.json) · [Séquences](Documentation/Diagrams/Exchange-validation.md) · [Swagger via la Gateway](http://localhost:8090/swagger-ui/index.html)

**`review-service` (MS5)** — Malek Massoudi

| Axe | Implémentation | Emplacement |
|---|---|---|
| **Monitoring Prometheus + Grafana** | Métriques métier Micrometer : avis créés et supprimés, avis enregistrés, note moyenne (`skillswap.reviews.*`) + tableau Grafana « Review Service » | [`infra/monitoring/grafana/dashboards/review-service-dashboard.json`](infra/monitoring/grafana/dashboards/review-service-dashboard.json) |
| **CI GitHub Actions** | Tests unitaires de `ReviewService`, puis build de l'image Docker et test de fumée (santé, métriques, Swagger, `401` sans jeton) | [`.github/workflows/review-service-ci.yml`](.github/workflows/review-service-ci.yml) |

---

## 5. Vérification & Tests rapides

### URLs principales
| Vérification | URL | Résultat attendu |
|---|---|---|
| **Eureka Dashboard** | http://localhost:8761 | `APIGATEWAYE`, `CONFIG-SERVER` et les 7 microservices (`LEARNING`, `SKILL`, `EXCHANGE`, `CREDIT`, `REVIEW`, `FORUM`, `RECOMMENDATION-SERVICE`) en **`UP`** |
| **Swagger unifié Gateway** | http://localhost:8090/swagger-ui.html | Menu avec les 7 microservices + bouton **Authorize** Keycloak |
| **Catalogue public via Gateway** | http://localhost:8090/api/skills | `200 OK` (14 compétences initiales) |
| **Forum public via Gateway** | http://localhost:8090/api/forum/topics | `200 OK` (liste paginée des sujets) |
| **Catégories via Gateway** | http://localhost:8090/api/categories | `200 OK` (5 catégories initiales) |
| **Sécurité JWT sans token** | http://localhost:8090/api/user-skills/me | `401 Unauthorized` |
| **Sécurité JWT sans token** | http://localhost:8090/api/credits/me | `401 Unauthorized` |
| **Actuator Health (`skill-service`)** | http://localhost:8082/actuator/health | `UP` (`db: MySQL`, `skillCatalog: READY` : 5 cat. / 14 skills) |
| **Actuator Info & Metrics** | http://localhost:8082/actuator/info · `/actuator/metrics` | Infos service + métriques HTTP |
| **Config Server** *(si lancé)* | http://localhost:8888/skill-service/default | JSON de configuration centralisée |
| **RabbitMQ Web UI** *(si lancé)* | http://localhost:15672 (`guest` / `guest`) | Exchange `skillswap.events` + une file par consommateur (`forum-service.queue`, `skill.review.queue`, `recommendation.*.queue`…) et leurs files mortes (DLQ) |

### Tests automatisés Maven (`skill-service`)
```powershell
cd Backend\skill-service
.\mvnw.cmd test
```
Exécute **20 tests d'intégration** contre MySQL (`skill_db_test`) : catalogue public, recherche, `401`/`403`/`409`/`400`, cycle complet `UserSkill` (OpenFeign, soft-delete, réactivation, RabbitMQ), consommateur idempotent `review.created`/`review.deleted`, Cercles 2-Way & 3-Way, Market Radar + Rareté, Endorsements/Badges/Top Mentors, Doublons/Fusion, `SkillPath` anti-cycle et détection des offres inactives.

---

## 6. Écarts et évolutions par rapport à la Validation 1 (V1 → V2)

| Dimension | Validation 1 (S4) | Validation 2 (Finale) | Justification |
|---|---|---|---|
| **Périmètre microservices** | 9 microservices envisagés (incluant `user-service` et `notification-service`) | **7 microservices métier** (MS1–MS7) | Retrait de `user-service` (identité portée directement par **Keycloak OIDC/JWT**) et `notification-service` suite aux retours de validation V1. |
| **Sécurité** | En-têtes simulés `X-User-Id` / `X-User-Roles` | **Keycloak OAuth2 / JWT** (`realm: skillswap` exporté), RBAC `USER`/`ADMIN`, `401`/`403` RFC 7807 | Sécurité centralisée et cryptographique sur la Gateway et tous les microservices ; Swagger OAuth2 + **Bearer JWT**. |
| **Communication inter-MS** | Appels REST isolés par service | **OpenFeign via Eureka (`lb://`)** + résilience (Resilience4j) **ET** bus asynchrone **RabbitMQ** (`skillswap.events`) | Découplage événementiel (`userskill.*`, `exchange.*`, `review.*`, `credit.*`, `forum.*`) + idempotence (`processed_events`). |
| **Service partagé avancé (MS7)** | Conception théorique | **Python / FastAPI + Neo4j** (`recommendation-service`), enregistré dans Eureka, routé par Gateway et consommé par Angular | Filtrage collaboratif graphe + classement empirique des formateurs, complémentaire aux classements déclaratifs de `skill-service`. |
| **Configuration centralisée** | Fichiers locaux `application.yml` | **Spring Cloud Config Server (`:8888`)** avec volume live `file:/config`, `@RefreshScope` et `POST /actuator/refresh` | Rechargement dynamique des propriétés sans redémarrage. |
| **Déploiement & Front-end** | Lancement manuel par service, sans front intégré | **`docker-compose.yml` global (18 conteneurs)** + **Frontend Angular 21** complet (152 tests Vitest) | Lancement en 1 commande et démo métier de bout en bout. |
| **Valeur ajoutée DevOps** | Non présente en V1 | **Prometheus + Grafana** (dashboard pré-provisionné), **CI/CD GitHub Actions**, **Kubernetes** (`k8s/`), **Déploiement Cloud** (Codespaces Azure / KillerCoda / AWS) | Observabilité, intégration continue, haute disponibilité et déploiement cloud. |

### 6.1 Écarts par microservice

| Microservice | Validation 1 (S4) | Validation 2 (Finale) | Justification |
|---|---|---|---|
| **MS1** (Emna) | `user-service` : profils des membres (H2) | **`learning-service`** : quiz, tentatives, badges et certificats (H2), certificat délivré seulement si l'échange est terminé (OpenFeign vers exchange + Resilience4j), révocation sur `userskill.deleted` | L'identité et le profil sont portés par Keycloak : un service de profils faisait doublon. |
| **MS2** (Amal) | Catalogue + compétences déclarées (MySQL) | Même cœur + Cercles 2-way/3-way, Market Radar, endorsements et Top Mentors, annuaire des noms de membres, consommateur idempotent `review.*` | Enrichissement métier, mêmes responsabilités. |
| **MS3** (Feryel) | Cycle de vie d'un échange, OpenFeign vers **user-service** et skill-service | Identifiants Keycloak (plus de user-service), vérification de l'offre via skill-service, **réservation des crédits à l'acceptation** (OpenFeign credit), séances avec double confirmation, publication fiable `exchange.completed` / `exchange.cancelled` via **outbox transactionnelle** | Suppression de user-service ; garantir qu'aucun événement n'est perdu. |
| **MS4** (Molka) | Portefeuille, escrow, `POST /holds` appelé par exchange, création du portefeuille sur l'événement `user.registered` de user-service | Portefeuille créé à la première connexion (identité Keycloak, plus de user-service), réservation sur `POST /api/credits/internal/holds` (eventId idempotent), libération / remboursement par événements avec **DLQ**, actions manuelles réservées à `ADMIN` / `credit_admin` | Pas de débit en double ; un membre ne peut pas se libérer des crédits lui-même. |
| **MS5** (Malek) | Base **H2**, éligibilité connue en consommant `exchange.completed` | Base **MySQL `review_db`**, éligibilité vérifiée en direct (OpenFeign `GET /api/exchanges/{id}` : échange terminé, vrai participant, bonne personne notée), publication `review.created` / `review.deleted` | Données persistantes en Docker ; contrôle au moment de l'avis. |
| **MS6** (Wiem) | `notification-service` : notifications in-app et e-mails, 100 % événementiel | **`forum-service`** : questions / réponses par compétence (MySQL `forum_db`), OpenFeign vers skill et exchange, badge Expert alimenté par `userskill.*`, publication `forum.*`, modération ADMIN, métriques Prometheus, refresh de config | Retrait de notification-service après la V1 ; le forum apporte une vraie entraide entre membres et alimente MS7 (`ASKED_ABOUT`). |
| **MS7** (équipe) | Conception théorique | **FastAPI + Neo4j**, 5 consommateurs (`userskill.*`, `exchange.completed`, `review.*`, `forum.topic.created`, `credit.transferred` → relation `PAID`), JWT Keycloak, enregistré dans Eureka et routé par la Gateway | Service partagé réalisé et utilisé par le front (« Pour toi »). |

Les diagrammes V2 (architecture globale et séquences par microservice) sont listés dans [`Documentation/Diagrams/README.md`](Documentation/Diagrams/README.md).

---

## 7. Structure du dépôt

```text
skillswap-4das6-g5/
├── .github/workflows/           # Pipelines CI/CD GitHub Actions (skill-service, MS7, learning-service, forum-service, credit-service, exchange-service, review-service)
├── Backend/
│   ├── ApiGatewayE/             # API Gateway Spring Cloud WebFlux (:8090) + Swagger unifié
│   ├── discovery-service/       # Serveur Eureka (:8761)
│   ├── eureka-server/           # Serveur Eureka alternatif (:8761) + Dockerfile
│   ├── config-server/           # Spring Cloud Config Server (:8888) + config/*.yml + Dockerfile
│   ├── learning-service/        # MS1 · Emna Trabelsi (:8081) + k8s/
│   ├── skill-service/           # MS2 · Amal Jemli (:8082 · MySQL + RabbitMQ + Keycloak + k8s/ + deploy/cloud/)
│   ├── exchange-service/        # MS3 · Feryel Bassem (:8083 · PostgreSQL + RabbitMQ + Keycloak)
│   ├── credit-service/          # MS4 · Molka Khlaifi (:8084 · MySQL + RabbitMQ + Keycloak + k8s/ + deploy/cloud/)
│   ├── review-service/          # MS5 · Malek Massoudi (:8085 · MySQL + RabbitMQ + Keycloak)
│   ├── forum-service/           # MS6 · Wiem Jlassi (:8086 · MySQL + RabbitMQ + OpenFeign + Keycloak + deploy/cloud/)
│   └── recommendation-service/  # MS7 · Service commun Python/FastAPI + Neo4j (:8087)
├── Frontend/                    # Application Angular 21 (:4200 · Nginx)
├── infra/
│   ├── keycloak/                # Realm exporté (skillswap-realm.json)
│   ├── mysql/                   # Script d'initialisation des bases (init.sql)
│   └── monitoring/              # Prometheus + Grafana provisioning & dashboard
├── Documentation/
│   ├── SkillSwap_V2_Postman_Collection.json  # Collection Postman globale V2 (Gateway + 7 MS)
│   ├── skillswap-realm.json                  # Export du realm Keycloak
│   ├── Keycloak-Realm.md                     # Documentation du realm Keycloak
│   ├── MS3-Exchange.postman_collection.json  # Collection Postman d'exchange-service
│   ├── DossierTechnique/                     # Dossiers techniques
│   ├── Presentation/                         # Supports de soutenance
│   └── Diagrams/                             # Architecture finale V2 + diagrammes de séquence
├── docker-compose.yml           # Orchestration globale (18 conteneurs)
└── README.md
```

---

## 8. Équipe projet (4DAS6 – Groupe 5)

| Membre | Responsabilité principale |
|---|---|
| **Amal Jemli** | MS2 `skill-service` · Eureka / Config Server · Coordination MS7 |
| **Feryel Bassem** | MS3 `exchange-service` · Coordination Front-end Angular |
| **Molka Khlaifi** | MS4 `credit-service` · RabbitMQ |
| **Malek Massoudi** | MS5 `review-service` · Keycloak |
| **Emna Trabelsi** | MS1 `learning-service` · API Gateway |
| **Wiem Jlassi** | MS6 `forum-service` · Docker Compose · Documentation |
