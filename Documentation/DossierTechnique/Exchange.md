# MS3 • Échanges et séances de formation

**SkillSwap · 4DAS6 · Groupe 5 · Validation 2**

Un apprenant demande une compétence offerte par un formateur. Exchange réserve le crédit à l’acceptation. Il attend deux confirmations distinctes avant de signaler la fin de la séance et de déclencher le règlement.

[Collection Postman](../MS3-Exchange.postman_collection.json) · [Séquences](../Diagrams/Exchange-validation.md) · [Code](../../Backend/exchange-service/src/main/java/tn/esprit/exchangeservice) · [Tests](../../Backend/exchange-service/src/test/java/tn/esprit/exchangeservice)

## Préparation

Suivre le [README Exchange](../../Backend/exchange-service/README.md) sur la branche intégrée. Depuis la racine, contrôler les services avec `docker compose ps`. Utiliser les mêmes options `-f` à chaque commande si une surcharge de ports est active.

| Élément | Preuve attendue |
|---|---|
| [Angular](http://localhost:4200/mes-echanges) | Requêtes relatives sous `/api/` envoyées par Nginx à la Gateway |
| [Eureka](http://localhost:8761/) | EXCHANGE-SERVICE UP sur 8083. Avec la surcharge, ouvrir [8762](http://localhost:8762/) |
| [Swagger](http://localhost:8090/swagger-ui/index.html) | Choisir Exchange Service, puis API Gateway. Vérifier le [contrat OpenAPI](http://localhost:8090/exchange/v3/api-docs) |
| Keycloak sur 8180 | Realm skillswap, identité dans `sub`, rôles dans `realm_access.roles` |
| PostgreSQL | Base dédiée `skillswap_exchange_db`, échanges, séances et événements à publier |
| [RabbitMQ](http://localhost:15672/) | Activité sur `skillswap.events` et les files après confirmation |
| [Prometheus](http://localhost:9090/targets) | Cible `exchange-service:9083/actuator/prometheus` UP |
| Grafana sur 3000 ou 13000 | Tableau SkillSwap Exchange, demandes par état et événements en attente |

## Démonstration métier depuis le front

1. Ouvrir deux profils de navigateur pour les comptes de test `learner` et `teacher` du README commun. Préparer une offre active du formateur, un crédit disponible et aucun échange actif identique.
2. Demander cette compétence depuis le compte apprenant. Le serveur extrait l’identité du JWT et vérifie l’offre auprès de Skill. La demande passe à PENDING.
3. Accepter côté formateur. Credit réserve le montant. Si le solde est insuffisant, vérifier le code 402 et le maintien de la demande en attente.
4. Planifier une séance sur un créneau libre. Générer le lien, attendre l’heure prévue, démarrer puis terminer la séance. Contrôler l’heure avec `docker compose exec exchange-service date`. Le DTO utilise une date locale sans décalage.
5. Confirmer avec le premier participant, puis avec l’autre. La séance passe de AWAITING_CONFIRMATION à COMPLETED. Vérifier les crédits et l’activité RabbitMQ. Une file déjà consommée peut contenir zéro message.
6. Retirer un échange clos de son historique et vérifier qu’il reste visible pour l’autre participant. Les dates de masquage sont indépendantes.

## Postman et sécurité

Importer la collection MS3 en complément de la collection globale. Dans Swagger, choisir Authorize, le client public `skillswap-swagger`, le scope openid et PKCE. Pour Postman, utiliser les jetons d’accès des comptes de test dans un environnement local. Ne pas exporter les secrets.

| Variable | Valeur |
|---|---|
| `gatewayUrl` | Par défaut `http://localhost:8090` |
| `learnerToken`, `teacherToken`, `adminToken` | JWT distincts sans préfixe Bearer. Utiliser `amal` pour ADMIN |
| `teacherId`, `skillId` | Identifiant Keycloak du formateur et identifiant numérique de la compétence offerte |
| `exchangeId`, `sessionId` | Renseignés automatiquement à la création. Ne pas les masquer par des variables d’environnement |
| `alternateId` | Autre échange de test compatible avec la variante choisie |

Exécuter une requête à la fois et consulter Test Results. Une requête ignorée indique une variable manquante. Les dossiers 02 à 04 modifient des données. Choisir une seule variante par demande. La date automatique correspond à UTC + deux minutes. Si le serveur utilise un autre fuseau, saisir un créneau futur selon son horloge.

| Test via la Gateway | Résultat attendu |
|---|---|
| GET `/api/exchanges/my` sans jeton | 401, identité absente |
| GET `/api/exchanges/admin/statistics` avec learner | 403, JWT valide sans ADMIN |
| Même appel avec amal | 200, statistiques globales |
| POST `/api/exchanges` avec compétence 0 | 400, Problem Details |
| Rejouer une demande active | 409, doublon |
| DELETE `/api/exchanges/{id}` par un participant sur un échange clos | 204, masquage individuel |

## Panne et reprise

Sur une instance de démonstration isolée, préparer une création valide sans doublon avant de couper Skill.

1. Lancer `docker compose stop skill-service` et attendre son indisponibilité.
2. Envoyer la création via la Gateway. Attendre 503 et vérifier qu’aucune demande n’a été créée. Si un 201 apparaît, contrôler les autres instances et ne pas rejouer la création.
3. Rétablir Skill avec `docker compose start skill-service` même si la démonstration échoue. Attendre UP dans Eureka avant de réessayer.
4. Pour RabbitMQ, ouvrir `OutboxRabbitTest.anOutageNeitherBlocksTheUserNorLosesTheEvent`. Le test coupe la liaison du client de test, vérifie l’annulation, l’événement PENDING et le nouvel envoi après reprise. Le broker de l’équipe reste disponible.

## Valeur ajoutée

- Dans Prometheus, comparer `up{job="exchange-service"}`, `skillswap_exchanges{status="PENDING"}` et `skillswap_outbox_pending` avant et après une demande. Distinguer une valeur nulle d’une absence de collecte.
- Montrer [Exchange Service CI](../../.github/workflows/exchange-service-ci.yml), les contrôles de configuration, les tests Maven avec PostgreSQL et RabbitMQ temporaires et la construction Docker. Le déploiement en production reste distinct.
- Modifier uniquement `welcome.message` dans `Backend/config-server/src/main/resources/config/exchange-service.yml`. Comparer GET `/api/exchanges/welcome` avant et après POST `/api/exchanges/admin/refresh` avec ADMIN. Restaurer la valeur et relancer le refresh. Le test démontre le rechargement du message uniquement.

## Deux minutes pour défendre le code

| Temps | Fichier à ouvrir | Question à préparer |
|---|---|---|
| 0–25 s | ExchangeController, CreateSecureExchangeRequest | Pourquoi extraire le demandeur du JWT ? Comment distinguer 400, 401 et 403 ? |
| 25–55 s | ExchangeService, SkillClient, CreditClient | La Gateway route les appels entrants. Eureka fournit les instances. Pourquoi refuser la création quand OpenFeign ne peut pas vérifier l’offre ? |
| 55–90 s | TrainingSessionService, ExchangeService.completeAndPublish | Pourquoi enregistrer l’événement et la clôture dans la même transaction PostgreSQL avant de publier ? |
| 90–120 s | OutboxRelay, ExchangeMetrics, SecurityConfig | Pourquoi un événement peut-il être livré plusieurs fois ? Montrer son identifiant stable, la mesure des événements en attente et la règle ADMIN. |

**Exercice personnel.** Sur une branche de travail, tester une limite de durée avec `@Max` dans ScheduleSessionRequest. Écrire un test à la limite et un autre juste au-dessus. Vérifier la création et la reprogrammation. Cette règle est un exercice de modification en direct.
