# MS3 • Séquences de validation

Les trois scénarios passent par la Gateway pour les appels métier du client. Les services se découvrent par nom dans Eureka.

## 1. Vérifier les droits

```mermaid
sequenceDiagram
    actor U as Utilisateur
    participant K as Keycloak
    participant G as Gateway
    participant E as Exchange
    U->>G: GET /api/exchanges/my sans jeton
    G-->>U: 401, identité requise
    U->>K: Connexion OAuth2 avec PKCE
    K-->>U: Jeton signé
    U->>G: GET /api/exchanges/admin/statistics + JWT
    G->>E: Routage vers EXCHANGE-SERVICE
    alt USER sans ADMIN
        E-->>G: 403
    else ADMIN
        E-->>G: 200, statistiques par état
    end
    G-->>U: Réponse HTTP
```

La ligne 401 représente le résultat visible au client. La configuration de sécurité peut rejeter la requête à la Gateway ou dans le service.

## 2. Vérifier une offre et réserver le crédit

```mermaid
sequenceDiagram
    actor A as Apprenant
    actor T as Formateur
    participant G as Gateway
    participant E as Exchange
    participant S as Skill
    participant C as Credit
    A->>G: POST /api/exchanges
    G->>E: Offre et identité JWT
    E->>S: OpenFeign, offre OFFERED du formateur
    alt Skill indisponible
        E-->>G: 503, aucune création
        G-->>A: Réessayer après rétablissement
    else Offre valide et demande unique
        E->>E: Enregistrer PENDING
        E-->>G: 201 et identifiant
        G-->>A: Demande envoyée
        T->>G: PATCH /api/exchanges/{id}/accept
        G->>E: JWT du destinataire
        E->>C: Réserver le crédit de la demande
        alt Crédit insuffisant
            C-->>E: 402
            E-->>G: 402, demande toujours PENDING
        else Réservation réussie
            C-->>E: Réservation confirmée
            E->>E: Enregistrer ACCEPTED
            E-->>G: 200
        end
        G-->>T: Résultat de la demande
    end
```

## 3. Double confirmation et reprise après panne

```mermaid
sequenceDiagram
    actor P as Participants
    participant G as Gateway
    participant E as Exchange
    participant D as PostgreSQL
    participant R as OutboxRelay
    participant B as RabbitMQ
    participant C as Consommateurs
    P->>G: Première confirmation après la séance
    G->>E: PATCH /api/training-sessions/{id}/confirm
    E->>D: Enregistrer la première confirmation
    E-->>G: AWAITING_CONFIRMATION
    G-->>P: 200
    P->>G: Seconde confirmation, autre identité
    G->>E: PATCH /api/training-sessions/{id}/confirm
    E->>D: Même transaction, clôture et événement exchange.completed
    D-->>E: Commit
    E-->>G: COMPLETED
    G-->>P: 200
    R->>D: Lire les événements à publier
    R->>B: Publier sur skillswap.events
    alt Broker indisponible
        R->>D: Conserver PENDING et planifier la reprise
        R->>B: Réessayer avec le même identifiant
    end
    B-->>R: Confirmation de publication
    R->>D: Marquer l’événement publié
    B-->>C: Livraison à Credit et Recommendation
```

Un accusé du broker confirme la publication, sans garantir que chaque consommateur a fini son traitement. L’identifiant de l’événement permet la déduplication. Le test de coupure automatisé utilise le chemin d’annulation, avec la même infrastructure de publication.
