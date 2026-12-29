# Keycloak et realm `skillswap`

## 1. À quoi sert Keycloak

Keycloak gère la connexion de SkillSwap : les comptes, les mots de passe et les rôles. Les microservices ne stockent aucun mot de passe. Ils vérifient le jeton (JWT) que Keycloak délivre.

Le **realm** `skillswap` est l’espace Keycloak réservé au projet, commun à tous les services.

| Réglage | Valeur |
|---|---|
| Adresse | `http://localhost:8180` |
| Inscription et réinitialisation du mot de passe | activées |
| Connexion avec l’e-mail | autorisée |
| HTTPS obligatoire | non (développement) |
| Protection contre la force brute | désactivée |

## 2. Applications (clients)

| Client | Utilisé par | Redirections autorisées |
|---|---|---|
| `skillswap-frontend` | Application Angular | `http://localhost:4200/*` |
| `skillswap-swagger` | Swagger UI | ports `8081` à `8087`, `8090` et `4200` |

Les deux sont des clients **publics** (sans secret) avec le flux *Authorization Code* et **PKCE** (`S256`). L’accès direct par mot de passe (*Direct Access Grants*) est aussi activé.

## 3. Rôles et comptes de test

| Rôle | Description |
|---|---|
| `USER` | Membre SkillSwap |
| `ADMIN` | Administrateur de la plateforme |
| `credit_admin` | Administrateur du service de crédits |

| Compte | Mot de passe | Rôles |
|---|---|---|
| `learner` | `learner123` | `USER` |
| `teacher` | `teacher123` | `USER` |
| `amal` | `amal123` | `USER`, `ADMIN`, `credit_admin` |
| `molka` | `molka123` | `USER`, `ADMIN`, `credit_admin` |

Ces comptes servent **uniquement au développement**.

> Un Keycloak installé plus tôt avec un autre fichier realm peut avoir d’autres mots de passe.

## 4. Démarrage et import

Le fichier à importer est `infra/keycloak/skillswap-realm.json` (copie identique dans `Documentation/`).

**Avec Docker** (import automatique), depuis la racine du projet :

```bash
docker compose up keycloak
```

L’administration est sur `http://localhost:8180/admin` (par défaut `admin` / `admin`).

**Sans Docker**, depuis le dossier `bin` de Keycloak (PowerShell) :

```powershell
.\kc.bat start-dev --http-port=8180
```

Puis, dans l’administration : créer un realm, choisir le fichier JSON et valider.

Un realm `skillswap` déjà présent n’est pas écrasé par l’import automatique.

## 5. Connexion et jeton

```mermaid
sequenceDiagram
    participant U as Utilisateur
    participant A as Angular ou Swagger
    participant K as Keycloak
    participant G as API Gateway
    participant S as Microservice
    U->>A: Se connecter
    A->>K: Redirection (PKCE)
    U->>K: Identifiant et mot de passe
    K-->>A: Code, puis jeton JWT
    A->>G: Requête + Authorization: Bearer
    G->>S: Requête transmise
    S-->>A: Réponse
```

- L’identifiant du membre est le champ `sub` du jeton.
- Les rôles sont dans `realm_access.roles`.
- `review-service` transmet le jeton à `exchange-service` (OpenFeign).
- `learning-service` vérifie lui-même le jeton, puis en tire `X-User-Id` et `X-User-Roles`.

## 6. Droits d’accès, `401` et `403`

| Code | Signification |
|---|---|
| `401` | Pas de jeton, jeton invalide ou expiré : il faut se connecter |
| `403` | Connecté, mais sans le droit d’effectuer l’action |

| Partie | Règle principale |
|---|---|
| Catalogue (catégories, compétences) | lecture publique, écriture réservée à `ADMIN` |
| Forum | lecture des sujets publique, `/api/forum/admin/**` réservé à `ADMIN` |
| Crédits | certaines actions réservées à `ADMIN` ou `credit_admin` |
| Échanges | connexion obligatoire |
| Avis | connexion obligatoire ; seul l’auteur modifie ou supprime son avis (`403`) |

## 7. Tester tous les services

Démarrer Keycloak, Eureka, la Gateway et le service à tester, puis ouvrir `http://localhost:8090/swagger-ui.html` et choisir le service en haut à droite.

Faire chaque ligne dans l’ordre : **sans connexion**, avec **`learner`** (`USER`), puis avec **`amal`** (`ADMIN`). Les résultats sont ceux attendus d’après le code.

| Service | Requête | Sans jeton | `learner` | `amal` |
|---|---|---|---|---|
| Skill | `GET /api/skills` (publique) | `200` | `200` | `200` |
| Skill | `GET /api/user-skills/me` | `401` | `200` | `200` |
| Skill | `GET /api/skills/stats` (admin) | `401` | `403` | `200` |
| Exchange | `GET /api/exchanges/my` | `401` | `200` | `200` |
| Credit | `GET /api/credits/me` | `401` | `200` | `200` |
| Credit | `GET /api/credits/admin/stats` (admin) | `401` | `403` | `200` |
| Learning | `GET /api/badges/me` | `401` | `200` | `200` |
| Recommendation | `GET /api/recommendations/skills` | `401` | `200` | `200` |
| Recommendation | `GET /api/recommendations/stats` (admin) | `401` | `403` | `200` |
| Forum | `GET /api/forum/topics` (publique) | `200` | `200` | `200` |
| Forum | `GET /api/forum/admin/reports` (admin) | `401` | `403` | `200` |
| Review | `GET /api/reviews/user/{userId}/given` | `401` | `200` | `200` |

`{userId}` est le champ `sub` du membre.

Pour changer de compte : **Authorize** puis **Logout**, ou une fenêtre de navigation privée.

Cas propre aux avis : avec `teacher`, supprimer un avis écrit par `learner` renvoie `403`.
