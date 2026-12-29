# Architecture Finale V2 & Diagrammes de Séquence — SkillSwap (4DAS6 – Groupe 5)

Ce document présente l'**architecture distribuée finale (Validation 2)** de SkillSwap ainsi que les **diagrammes de séquence** des principaux scénarios multi-services.

---

## 1. Architecture Globale Finale (V2 — 18 conteneurs Docker)

```mermaid
flowchart TB
    User["Utilisateur / Navigateur"] --> Front["Frontend Angular 21 (:4200 · Nginx)"]
    User --> Swagger["Swagger UI Unifié (:8090/swagger-ui.html)"]

    Front --> GW["ApiGatewayE (:8090 · Spring Cloud Gateway lb://)"]
    Swagger --> GW
    Front <--> KC["Keycloak IAM (:8180 · realm: skillswap)"]
    GW -. "Validation JWT (JWKS)" .-> KC

    GW <--> Eureka["discovery-service / Eureka (:8761)"]
    Config["config-server (:8888 · file:/config)"] --> Eureka

    GW --> MS1["MS1 · learning-service (:8081)"]
    GW --> MS2["MS2 · skill-service (:8082)"]
    GW --> MS3["MS3 · exchange-service (:8083)"]
    GW --> MS4["MS4 · credit-service (:8084)"]
    GW --> MS5["MS5 · review-service (:8085)"]
    GW --> MS6["MS6 · forum-service (:8086)"]
    GW --> MS7["MS7 · recommendation-service (:8087 · FastAPI)"]

    MS1 --> H2[("H2 en mémoire\nlearningdb")]
    MS2 --> MySQL[("MySQL 8.4 (:3306)\nskill_db · credit_db · review_db · forum_db")]
    MS4 --> MySQL
    MS5 --> MySQL
    MS6 --> MySQL
    MS3 --> PG[("PostgreSQL (:5432)\nskillswap_exchange_db")]
    MS7 --> Neo4j[("Neo4j (:7687)\nGraphe :Member / :Skill")]

    MS1 -. "OpenFeign (lb://)" .-> MS3
    MS3 -. "OpenFeign (lb://)" .-> MS2
    MS3 -. "OpenFeign (lb://)" .-> MS4
    MS6 -. "OpenFeign (lb://)" .-> MS2

    MS2 <--> RMQ["RabbitMQ (:5672 / :15672)\nExchange: skillswap.events"]
    MS1 <--> RMQ
    MS3 --> RMQ
    MS4 <--> RMQ
    MS5 --> RMQ
    MS6 <--> RMQ
    RMQ --> MS7

    Prom["Prometheus (:9090)"] -- "Scrape /actuator/prometheus (5s)" --> MS2
    Graf["Grafana (:3000)"] --> Prom
```

---

## 2. Diagramme de Séquence — Authentification Keycloak & Routage API Gateway (`401` / `403` / `200`)

```mermaid
sequenceDiagram
    actor U as Membre (Angular / Swagger)
    participant KC as Keycloak (:8180)
    participant GW as ApiGatewayE (:8090)
    participant EU as Eureka (:8761)
    participant SK as skill-service (:8082)

    Note over U,GW: Cas 1 — Appel sans jeton JWT
    U->>GW: GET /api/user-skills/me (sans Authorization)
    GW-->>U: 401 Unauthorized

    Note over U,KC: Authentification OIDC (Authorization Code + PKCE)
    U->>KC: Login (amal / amal123 ou learner / learner123)
    KC-->>U: Access Token JWT (sub, realm_access.roles)

    Note over U,SK: Cas 2 — Rôle insuffisant (USER sur route ADMIN)
    U->>GW: POST /api/categories (Bearer JWT ROLE_USER)
    GW->>KC: Validation signature JWKS (cache)
    GW->>EU: Résolution lb://skill-service
    GW->>SK: POST /api/categories (Bearer JWT)
    SK-->>GW: 403 Forbidden (RFC 7807)
    GW-->>U: 403 Forbidden

    Note over U,SK: Cas 3 — Appel autorisé (ADMIN)
    U->>GW: POST /api/categories (Bearer JWT ROLE_ADMIN)
    GW->>SK: POST /api/categories (Bearer JWT)
    SK-->>GW: 201 Created
    GW-->>U: 201 Created
```

---

## 3. Diagramme de Séquence — Scénario Métier Complet (Compétence → Échange → Escrow → Avis → Neo4j MS7)

```mermaid
sequenceDiagram
    actor M as Apprenant / Mentor
    participant SK as skill-service (MS2)
    participant EX as exchange-service (MS3)
    participant CR as credit-service (MS4)
    participant RV as review-service (MS5)
    participant RMQ as RabbitMQ (skillswap.events)
    participant REC as recommendation-service (MS7 · Neo4j)

    M->>SK: POST /api/user-skills (OFFERED / WANTED)
    SK->>RMQ: Publish userskill.created
    RMQ->>REC: Consume userskill.created → MERGE (:Member)-[:OFFERS/:WANTS]->(:Skill)

    M->>EX: POST /api/exchanges (Demande d'échange)
    EX->>SK: OpenFeign GET /api/user-skills/{id} (vérifie compétence active)
    EX->>CR: OpenFeign POST /api/credits/internal/holds (blocage 1 crédit en escrow)
    CR-->>EX: 201 Hold CREATED
    EX-->>M: 201 Exchange PENDING → ACCEPTED → COMPLETED
    EX->>RMQ: Publish exchange.completed
    RMQ->>CR: Consume exchange.completed → Transfert crédit au mentor
    RMQ->>REC: Consume exchange.completed → MERGE (:Member)-[:LEARNED/:TAUGHT]->(:Skill)

    M->>RV: POST /api/reviews (note 5/5)
    RV->>RMQ: Publish review.created
    RMQ->>SK: Consume review.created (idempotent via processed_events) → maj averageRating
    RMQ->>REC: Consume review.created → MERGE (:Member)-[:RATED]->(:Member)

    M->>REC: GET /api/recommendations/teachers?skillId=1
    REC-->>M: Classement temps réel des meilleurs enseignants (Neo4j Cypher)
```

---

## 4. Diagramme de Séquence — Rafraîchissement Dynamique via Spring Cloud Config Server

```mermaid
sequenceDiagram
    actor A as Admin / Développeur
    participant FS as config/skill-service.yml (volume file:/config)
    participant CFG as config-server (:8888)
    participant SK as skill-service (:8082 · @RefreshScope)

    A->>SK: GET /api/skills/welcome
    SK-->>A: "Welcome to SkillSwap Skill Service (configuration locale)"

    A->>FS: Modification de welcome.message (sans rebuilder ni redémarrer)
    A->>SK: POST /actuator/refresh (Content-Type: application/json)
    SK->>CFG: GET /skill-service/default
    CFG->>FS: Lecture temps réel de file:/config/skill-service.yml
    CFG-->>SK: Nouvelles propriétés JSON
    SK-->>A: 200 OK ["welcome.message"]

    A->>SK: GET /api/skills/welcome
    SK-->>A: "Welcome to Spring Cloud Config Server — SkillSwap Skill Service (MS2)"
```

---

## 5. Diagramme de Séquence — Évaluation et Certificat (Quiz → Vérification de l'échange → Certificat → Révocation)

```mermaid
sequenceDiagram
    actor A as Apprenant (Angular)
    participant GW as ApiGatewayE (:8090)
    participant LS as learning-service (MS1 · :8081)
    participant EX as exchange-service (MS3)
    participant DB as H2 (learningdb)
    participant RMQ as RabbitMQ (skillswap.events)
    participant SK as skill-service (MS2)

    Note over A,GW: Chaque appel porte le jeton JWT Keycloak, vérifié par la Gateway puis par learning-service

    A->>GW: POST /api/quizzes/{id}/attempts (réponses, exchangeId)
    GW->>LS: lb://LEARNING-SERVICE (Bearer JWT)
    LS->>EX: OpenFeign GET /api/exchanges/{id} (JWT de l'apprenant)
    EX-->>LS: Échange COMPLETED
    LS->>LS: Correction automatique du quiz
    LS->>DB: Enregistre tentative, progression et badge
    LS->>RMQ: Publish assessment.passed, badge.awarded (si réussi, après commit)
    LS-->>A: 201 Created (score, réussite, badge)

    A->>GW: POST /api/certificates (attemptId)
    GW->>LS: lb://LEARNING-SERVICE (Bearer JWT)
    LS->>EX: OpenFeign GET /api/exchanges/{id} (circuit breaker Resilience4j)
    alt Échange terminé, même compétence, bon apprenant
        EX-->>LS: Échange COMPLETED
        LS->>DB: Enregistre le certificat (code unique)
        LS->>RMQ: Publish certificate.issued (après commit)
        LS-->>A: 201 Created (certificat)
    else Échange non terminé ou exchange-service indisponible
        LS-->>A: 409 Conflict (aucun certificat sans vérification)
    end

    Note over SK,LS: Asynchrone — un membre retire une compétence de son profil
    SK->>RMQ: Publish userskill.deleted
    RMQ->>LS: Consume userskill.deleted
    LS->>DB: Révoque les certificats de cette compétence
    LS->>RMQ: Publish certificate.revoked
```
