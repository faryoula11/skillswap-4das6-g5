# MS4 · credit-service — Diagrammes de séquence

Microservice porté par **Molka Khlaifi** (4DAS6 – Groupe 5).
Portefeuille de crédits-temps (1 crédit = 1 heure d'échange) : bonus de bienvenue, blocage des crédits
pendant un échange (*escrow*), transfert à l'enseignant ou remboursement à l'apprenant.

| Élément | Valeur |
|---|---|
| Port | `8084` (appelé via la Gateway `:8090`, route `lb://CREDIT-SERVICE`, `/api/credits/**`) |
| Base | MySQL `credit_db` (Docker) · H2 en mémoire (profil `dev`) |
| Sécurité | JWT Keycloak (realm `skillswap`) · rôles `USER`, `ADMIN`, `credit_admin` |
| Synchrone | appelé par **exchange-service** via OpenFeign (`@FeignClient(name = "credit-service")`) |
| Asynchrone | RabbitMQ, exchange `skillswap.events`, file `credit-service.queue` (+ DLQ) |
| Documentation | `http://localhost:8090/swagger-ui.html` → « Credit Service » |
| Monitoring | `/actuator/prometheus` → Prometheus `:9090` → Grafana `:3000` (tableau « Credit Service ») |

---

## 1. Inscription : création du portefeuille et bonus de bienvenue

```mermaid
sequenceDiagram
    autonumber
    actor U as Utilisateur (Angular)
    participant KC as Keycloak
    participant GW as API Gateway :8090
    participant CR as credit-service :8084
    participant DB as MySQL credit_db

    U->>KC: Connexion (Authorization Code + PKCE)
    KC-->>U: access_token (JWT, sub = userId)
    U->>GW: GET /api/credits/me (Bearer JWT)
    GW->>GW: Vérifie le JWT (signature, expiration)
    GW->>CR: lb://CREDIT-SERVICE (Eureka) + JWT
    CR->>CR: Re-vérifie le JWT, extrait sub
    CR->>DB: findByUserId(sub)
    alt Portefeuille inexistant
        CR->>DB: INSERT wallet (solde = 3.00) + transaction WELCOME_BONUS
    end
    CR-->>GW: 200 WalletResponse
    GW-->>U: 200 { balance: 3.00, status: ACTIVE }

    Note over CR: Pas de user-service : les comptes sont gérés par Keycloak.<br/>Le portefeuille est créé à la première connexion (ou par exchange-service via ensureMyWallet).
```

## 2. Échange accepté : blocage des crédits (OpenFeign + gestion des erreurs)

```mermaid
sequenceDiagram
    autonumber
    actor T as Enseignant
    participant GW as API Gateway
    participant EX as exchange-service
    participant EU as Eureka
    participant CR as credit-service
    participant DB as MySQL credit_db

    T->>GW: PATCH /api/exchanges/{id}/accept (Bearer JWT)
    GW->>EX: lb://EXCHANGE-SERVICE
    EX->>EU: Résoudre « credit-service »
    EU-->>EX: instance(s) disponible(s) (répartition de charge)
    EX->>CR: OpenFeign POST /api/credits/internal/holds<br/>{exchangeId, learnerUserId, providerUserId, amount, eventId}
    CR->>DB: Verrouille les 2 portefeuilles (ordre fixe, pas de deadlock)
    alt Solde suffisant
        CR->>DB: Débite l'apprenant · INSERT credit_hold (HELD) · transaction HOLD
        CR-->>EX: 201 HoldResponse
        EX-->>T: 200 échange ACCEPTED
    else Solde insuffisant
        CR-->>EX: 402 Problem Details (INSUFFICIENT_CREDITS)
        EX-->>T: erreur métier « pas assez de crédits »
    else Réservation déjà existante / portefeuille gelé
        CR-->>EX: 409 Problem Details
    else credit-service arrêté
        EX--xCR: connexion refusée
        EX-->>T: 503 CreditServiceUnavailableException (l'échange n'est pas accepté)
    end
```

## 3. Fin de l'échange : transfert ou remboursement (RabbitMQ)

```mermaid
sequenceDiagram
    autonumber
    participant EX as exchange-service
    participant MQ as RabbitMQ (skillswap.events)
    participant CR as credit-service
    participant DB as MySQL credit_db
    participant NT as Abonnés (notification, recommandation…)

    alt Échange terminé
        EX->>MQ: exchange.completed {eventId, exchangeId}
        MQ->>CR: credit-service.queue
        CR->>DB: eventId déjà traité ? (ProcessedEvent)
        CR->>DB: hold RELEASED · crédit enseignant (TRANSFER_IN) · TRANSFER_OUT apprenant
        CR->>MQ: credit.transferred
    else Échange annulé
        EX->>MQ: exchange.cancelled {eventId, exchangeId}
        MQ->>CR: credit-service.queue
        CR->>DB: hold REFUNDED · re-crédit apprenant (REFUND)
        CR->>MQ: credit.refunded
    end
    opt Solde sous le seuil (1.00)
        CR->>MQ: credit.low-balance
    end
    MQ-->>NT: événements credit.*
    Note over CR,MQ: Accusé manuel (ack) · 3 essais · ensuite le message part en DLQ<br/>(credit-service.dlq) au lieu d'être perdu.
```

## 4. Sécurité : 401 sans jeton, 403 avec un mauvais rôle

```mermaid
sequenceDiagram
    autonumber
    actor L as Apprenant (rôle USER)
    actor A as Admin (ADMIN / credit_admin)
    participant GW as API Gateway
    participant CR as credit-service

    L->>GW: GET /api/credits/me (sans jeton)
    GW-->>L: 401 Unauthorized
    L->>GW: GET /api/credits/admin/stats (JWT rôle USER)
    GW->>CR: lb://CREDIT-SERVICE
    CR->>CR: @PreAuthorize hasAnyRole('ADMIN','credit_admin') → refus
    CR-->>L: 403 Problem Details « Accès interdit »
    A->>GW: GET /api/credits/admin/stats (JWT rôle ADMIN)
    GW->>CR: lb://CREDIT-SERVICE
    CR-->>A: 200 CreditStatsResponse
```

## 5. Configuration centralisée (Config Server)

```mermaid
sequenceDiagram
    autonumber
    participant CR as credit-service
    participant CS as config-server :8888
    actor U as Utilisateur

    CR->>CS: Démarrage : GET /credit-service/mysql
    CS-->>CR: config/application.yml + config/credit-service.yml
    Note over CR: optional:configserver → si le Config Server est absent,<br/>le service démarre avec son application.yml local
    U->>CR: GET /api/credits/welcome (via Gateway)
    CR-->>U: { message: "… Config Server", welcomeBonus: 3.00, lowBalanceThreshold: 1.00 }
```
