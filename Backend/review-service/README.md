# `review-service` (MS5) — SkillSwap

Microservice des avis : après un échange terminé, chaque participant peut noter l’autre (1 à 5) et laisser un commentaire.

- **Port** : `8085` · **Eureka** : `REVIEW-SERVICE`
- **API Gateway** : `http://localhost:8090/api/reviews/**`
- **Swagger UI** : `http://localhost:8090/swagger-ui.html` (choisir **Review Service**)
- **Base de données** : MySQL `review_db` (`:3306`)
- **Technologies** : Java 17, Spring Boot, Spring Data JPA, Spring Security (JWT), OpenFeign, RabbitMQ, springdoc
- **Responsable** : Malek Massoudi

## 1. API

Tous les endpoints demandent un jeton JWT.

| Méthode | Chemin | Rôle |
|---|---|---|
| `POST` | `/api/reviews` | Créer un avis (`201`) |
| `GET` | `/api/reviews/{id}` | Lire un avis |
| `PUT` | `/api/reviews/{id}` | Modifier son avis |
| `DELETE` | `/api/reviews/{id}` | Supprimer son avis (`204`) |
| `GET` | `/api/reviews/user/{userId}/received` | Avis reçus par un membre |
| `GET` | `/api/reviews/user/{userId}/given` | Avis donnés par un membre |
| `GET` | `/api/reviews/user/{userId}/average` | Moyenne reçue (`0.0` sans avis) |
| `GET` | `/api/reviews/exchange/{exchangeId}/reviewer/{reviewerId}/exists` | Ce membre a-t-il déjà noté cet échange ? |

Exemple de création :

```json
{
  "exchangeId": 2,
  "reviewedId": "identifiant Keycloak de l'autre participant",
  "rating": 5,
  "comment": "Très bon cours Angular"
}
```

`userId` et `reviewedId` sont des identifiants Keycloak (claim `sub`). L’auteur de l’avis est toujours lu dans le jeton, jamais dans le corps de la requête.

## 2. Règles métier

- L’échange doit être `COMPLETED`.
- L’auteur doit avoir participé à l’échange et ne peut noter que l’autre participant.
- Un seul avis par auteur et par échange.
- Note entre 1 et 5, commentaire de 1000 caractères au maximum.
- Seul l’auteur peut modifier ou supprimer son avis.

| Code | Cas |
|---|---|
| `400` | Données invalides |
| `401` | Jeton absent ou invalide |
| `403` | Avis d’un autre membre, ou accès à l’échange refusé |
| `404` | Avis ou échange introuvable |
| `409` | Règle métier non respectée (auto-évaluation, doublon, échange non terminé, non-participant) |
| `503` | `exchange-service` indisponible |

## 3. Communication avec les autres services

**Synchrone (OpenFeign)** : `GET /api/exchanges/{id}` sur `exchange-service`, avec le jeton de l’utilisateur transmis.

**Asynchrone (RabbitMQ)** : exchange de type topic `skillswap.events`.

| Événement | Publié quand |
|---|---|
| `review.created` | Un avis est créé, ou modifié (nouvelle note) |
| `review.deleted` | Un avis est supprimé, ou modifié (ancienne note) |

Champs : `eventId`, `eventType`, `reviewId`, `exchangeId`, `reviewerId`, `reviewedId`, `skillId`, `rating`, `occurredAt`.

`skill-service` consomme ces événements pour recalculer la note moyenne de la compétence. Si RabbitMQ est arrêté, l’avis est quand même enregistré, mais l’événement est perdu et une erreur est journalisée.

## 4. Lancer en local

Prérequis : MySQL (`3306`), RabbitMQ (`5672`), Keycloak (`8180`, realm `skillswap`), Eureka (`8761`). Pour créer un avis, `exchange-service` doit aussi tourner.

Depuis `Backend/review-service`, sous Windows :

```powershell
.\mvnw.cmd spring-boot:run
```

Avec Docker, depuis la racine du projet :

```bash
docker compose up --build review-service
```

## 5. Test rapide

1. Se connecter dans Swagger avec un participant d’un échange terminé.
2. `POST /api/reviews` : réponse `201`.
3. Vérifier que `ratingCount` de la compétence augmente (`GET /api/skills/{id}`).
4. Refaire le même `POST` : réponse `409`.
5. Avec un autre compte, `DELETE` sur cet avis : réponse `403`.

## 6. Limites actuelles

- La moyenne d’un membre réunit les avis reçus comme formateur et comme apprenant.
- 8 tests unitaires couvrent `ReviewService` et la validation de la note ; la modification d’un avis n’est pas encore testée.
- Métriques Prometheus sur `/actuator/prometheus` et CI GitHub Actions (tests et image Docker) ; pas encore de manifestes Kubernetes.