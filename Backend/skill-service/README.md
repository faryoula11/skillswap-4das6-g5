# `skill-service` (MS2) — SkillSwap

Microservice souverain de SkillSwap responsable du catalogue officiel, des compétences déclarées par les membres (`OFFERED` / `WANTED`) et des fonctionnalités métier avancées (Cercles d'échange, Market Radar, Endorsements & Badges, Fusion de doublons, Parcours de prérequis `SkillPath`, Fraîcheur des offres).

- **Port** : `8082` · **Eureka** : `SKILL-SERVICE`
- **API Gateway** : `http://localhost:8090/api/skills/**`, `/api/categories/**`, `/api/user-skills/**`
- **Swagger UI (OAuth2 + Bearer JWT)** : `http://localhost:8090/swagger-ui.html` (direct : `http://localhost:8082/swagger-ui.html`)
- **Actuator & Prometheus** : `/actuator/health`, `/actuator/info`, `/actuator/metrics`, `/actuator/prometheus`, `POST /actuator/refresh`
- **Base de données** : MySQL `skill_db` (`:3306`, zéro H2)
- **Responsable** : Amal Jemli (`Amal.Jemli@esprit.tn`)

---

## 1. Fonctionnalités métier & Règles d'intégrité

- **CRUD complet + Soft Delete & Réactivation** : `DELETE /api/user-skills/{id}` désactive (`active = false`) pour préserver l'historique d'`exchange-service` ; une redéclaration réactive proprement l'enregistrement.
- **Anti-contradiction `OFFERED` ↔ `WANTED`** : impossible de déclarer la même compétence active à la fois en enseignement et en recherche (`409 Conflict`).
- **Cercles d'échange 2-Way (`A ↔ B`) et 3-Way (`A → B → C → A`)** : détection de cycles orientés avec score de compatibilité `/100` (`GET /api/user-skills/swap-circles`), visualisés en **graphe triangle SVG** (`A → B → C → A`) sur le Front-end, plus un **Simulateur « Et si… ? » (What-If)** en lecture seule (`GET /api/user-skills/swap-circles/simulate`) permettant de prévisualiser les nouveaux cercles débloqués avant ajout.
- **Market Radar + Score de rareté pédagogique (`/100`)** : analyse offre/demande (`PENURIE_CRITIQUE`, `HAUTE_DEMANDE`, `EQUILIBRE`, `SATURE`, `INACTIF`) et rareté pondérée par niveau des mentors (`GET /api/skills/market-radar`).
- **Endorsements entre pairs, Badges dynamiques & Top Mentors** : anti auto-endorsement (`400`), unicité par pair (`409`), progression automatique `NOUVEAU` → `CONFIRME` → `MENTOR_VERIFIE` → `TOP_MENTOR`.
- **Parcours de prérequis (`SkillPath`)** : graphe pédagogique MySQL avec résolution topologique, taux de préparation personnalisé et détection anti-cycle BFS (`GET /api/skills/{id}/path`).
- **Détection des offres inactives / fraîcheur** : détection des offres non actualisées + confirmation de disponibilité (`GET /api/user-skills/me/stale`, `PATCH /api/user-skills/{id}/refresh`).
- **Détection & fusion de doublons (`ADMIN`)** : similarité lexicale (normalisation + Levenshtein) et fusion transactionnelle avec réaffectation des `UserSkill`, migration des endorsements et synchronisation RabbitMQ (`GET /api/skills/duplicates`, `POST /api/skills/merge`).
- **Gestion d'erreurs normalisée RFC 7807** (`400`, `401`, `403`, `404`, `409`).

---

## 2. Sécurité Keycloak, Config Server & Communication

- **Keycloak OAuth2 Resource Server (JWT)** : validation cryptographique via `jwk-set-uri` / `issuer-uri`, extraction des rôles `ROLE_USER` et `ROLE_ADMIN`, identité lue exclusivement depuis le claim `sub` du JWT (`401` sans token, `403` sans rôle `ADMIN`).
- **Swagger Bearer JWT + OAuth2** : schémas `bearerAuth` (`HTTP Bearer JWT`) et `keycloak` (`OAuth2 PKCE`) accessibles via la Gateway.
- **RabbitMQ (`skillswap.events`)** :
  - **Producteur** : publie `userskill.created` (création, réactivation, mise à jour de niveau, fusion) et `userskill.deleted` vers `recommendation-service` (Neo4j).
  - **Consommateur idempotent** : écoute `review.created` et `review.deleted` avec table `processed_events` pour recalculer `averageRating` sans double comptage.
- **Spring Cloud Config Server (`@RefreshScope`)** : `GET /api/skills/welcome` lit `welcome.message` depuis `config-server` (`:8888`) et se recharge à chaud via `POST /actuator/refresh` sans redémarrage.

---

## 3. Valeur ajoutée (Monitoring, CI/CD, Kubernetes & Cloud)

- **Monitoring Prometheus + Grafana** : `micrometer-registry-prometheus` + 4 métriques métier custom (`skillswap_catalog_skills`, `skillswap_catalog_categories`, `skillswap_userskills_offered`, `skillswap_userskills_wanted`) scrapées par Prometheus (`:9090`) et visualisées sur le dashboard Grafana pré-provisionné (`:3000`, `admin`/`admin`).
- **CI/CD GitHub Actions** : [`.github/workflows/skill-service-ci.yml`](../../.github/workflows/skill-service-ci.yml) — 4 jobs automatisés (20 tests Maven MySQL 8.4, build & smoke test Docker, `pytest` MS7, validation Kubernetes).
- **Kubernetes** : [`k8s/`](k8s/) — `Deployment` **2 replicas** (`RollingUpdate`), `readinessProbe` + `livenessProbe`, `Service` (`NodePort :30082`), `HorizontalPodAutoscaler` (**2 → 5 pods** à 70% CPU), `ConfigMap` & `Secret`.
- **Déploiement Cloud Docker** : [`deploy/cloud/`](deploy/cloud/) — stack cloud légère (`MySQL + skill-service + Prometheus + Grafana`) avec déploiement 1-commande sur **GitHub Codespaces (Azure)**, **KillerCoda** et **AWS EC2**.

---

## 4. Tests Automatisés

```powershell
cd Backend\skill-service
.\mvnw.cmd test
```

**20/20 tests d'intégration MySQL PASS** : catalogue, sécurité `401`/`403`, gestion `400`/`409`, cycle `UserSkill` (anti-contradiction, soft-delete, réactivation), consommateur RabbitMQ idempotent, Cercles 2/3-Way, Market Radar + Rareté, Endorsements/Badges + `endorsedByMe`, Fusion de doublons, `SkillPath` anti-cycle et fraîcheur des offres.
