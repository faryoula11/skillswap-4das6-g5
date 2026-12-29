# exchange-service

[Guide de démonstration](../../Documentation/DossierTechnique/Exchange.md) · [Collection Postman](../../Documentation/MS3-Exchange.postman_collection.json) · [Diagrammes](../../Documentation/Diagrams/Exchange-validation.md)

## Démarrage et vérification

Pour la pile complète, utiliser la branche intégrée à la racine du dépôt. Ouvrir [Swagger](http://localhost:8090/swagger-ui/index.html), choisir **Exchange Service** puis **API Gateway**. Authentification Keycloak avec le client public `skillswap-swagger`, le scope `openid` et PKCE. La branche individuelle contient le client Config et dépend des services partagés pour la démo complète.

```sh
docker compose up -d --build
python Backend/exchange-service/verify_exchange.py --roles --monitoring
```

Pour une machine qui utilise déjà 3306, 8761 ou 3000, lancer à la racine de la branche intégrée avec Compose 2.24.4 ou ultérieur. Les ports hôtes deviennent 3307, 8762 et 13000. Les ports internes restent identiques.

```sh
docker compose -f docker-compose.yml -f Backend/compose.exchange-local.yml up -d --build
python Backend/exchange-service/verify_exchange.py --eureka 8762 --roles --monitoring
```

**Configuration.** Exchange interroge Config Server sur le port 8888. Le message local prend le relais si le serveur est absent. Le rôle ADMIN permet de recharger le message avec `POST /api/exchanges/admin/refresh`. Relire `GET /api/exchanges/welcome` avec un JWT valide.

**Supervision.** Prometheus collecte les métriques sur le port interne 9083. Ouvrir le tableau SkillSwap Exchange dans [Grafana](http://localhost:3000/d/skillswap-exchange/) ou [Grafana avec surcharge locale](http://localhost:13000/d/skillswap-exchange/). Le workflow **Exchange Service CI** vérifie les tests Maven et la construction Docker.

Échanges et séances de formation (port `8083`, PostgreSQL `skillswap_exchange_db`).

## Index anti-doublons

Un apprenant ne peut avoir qu'un échange `PENDING` ou `ACCEPTED` avec le même formateur pour la même compétence.
Le service le vérifie à la création ; l'index `uk_exchange_actif` le garantit aussi pour les demandes simultanées.
Dans les deux cas, `POST /api/exchanges` répond **409**.

Hibernate ne crée pas cet index : **chaque membre lance la procédure une fois sur sa base.** Sans l'index, le service
fonctionne, mais deux demandes simultanées peuvent créer un doublon.

| Fichier | Effet |
|---|---|
| `sql/diagnostic-doublons.sql` | Lecture seule : liste les doublons actifs |
| `sql/V001__index_unique_echange_actif.sql` | Crée l'index ; s'arrête sans rien changer s'il reste un doublon |

Les scripts ne sont jamais lancés automatiquement. Les commandes ci-dessous s'exécutent en PowerShell depuis
`Backend/exchange-service` ; `psql` demande le mot de passe. Adapte le numéro de version dans le chemin.

### 1. Diagnostiquer

```powershell
$pg = "C:\Program Files\PostgreSQL\18\bin"
& "$pg\psql.exe" -X -h localhost -U postgres -d skillswap_exchange_db -P pager=off -v ON_ERROR_STOP=1 -f sql/diagnostic-doublons.sql
```

Si la partie « 2. doublons » est vide, passe à l'étape 3.

### 2. Traiter les doublons

L'équipe choisit, groupe par groupe, l'échange à garder. Les autres s'annulent **depuis l'application, jamais en SQL** :
un échange `ACCEPTED` a des crédits réservés, que seule l'annulation par le service rembourse.
Un échange dont la séance a commencé ne peut plus être annulé : il faut le mener à terme.

Relance ensuite le diagnostic.

### 3. Sauvegarder, puis créer l'index

Arrête exchange-service, puis :

```powershell
& "$pg\pg_dump.exe" -h localhost -U postgres -d skillswap_exchange_db -F c -f "$HOME\skillswap_exchange_avant_V001.dump"
& "$pg\psql.exe" -X -h localhost -U postgres -d skillswap_exchange_db -v ON_ERROR_STOP=1 -f sql/V001__index_unique_echange_actif.sql
```

La dernière ligne affichée doit être `COMMIT`. Relance le diagnostic : `uk_exchange_actif` apparaît dans « 4. index ».

- `V001 annulee : … doublons actifs` : retour à l'étape 2, rien n'a été créé.
- Index déjà existant : le script a déjà été appliqué, rien n'a changé.
- Retour arrière : `DROP INDEX uk_exchange_actif;` (aucune donnée n'est touchée).

**Limite :** les anciens échanges sans identifiants Keycloak ne sont pas couverts.

## Noms des partenaires

`GET /api/exchanges/partners` renvoie le prénom et le nom des partenaires de l'utilisateur connecté, pour ses propres
échanges uniquement. Keycloak reste la référence : la table `participants` n'en est qu'une copie minimale
(identifiant Keycloak, prénom, nom, date du JWT), sans e-mail ni token.

- **Alimentation :** quand un membre appelle `/api/exchanges/**` ou `/api/training-sessions/**`, le service retient les
  claims `given_name` et `family_name` de son JWT validé. Personne ne peut enregistrer le nom d'un autre.
- **Mise à jour :** au prochain passage du membre avec un JWT plus récent.
- **Membre jamais passé :** il est absent de la réponse, et l'interface affiche « Formateur » ou « Apprenant ».
- **Compte supprimé dans Keycloak :** la ligne s'efface à la main, avec
  `DELETE FROM participants WHERE keycloak_id = '...';`. Après un effacement, redémarre le service : il garde en mémoire
  les noms déjà enregistrés.

La table est créée au démarrage (`ddl-auto=update`). Pour la créer soi-même, ou si `ddl-auto` est désactivé, le script
équivalent peut être relancé sans risque :

```powershell
& "$pg\psql.exe" -X -h localhost -U postgres -d skillswap_exchange_db -v ON_ERROR_STOP=1 -f sql/V002__participants.sql
```

## Événements RabbitMQ (Transactional Outbox)

Les événements `exchange.completed` et `exchange.cancelled` sont enregistrés dans la table `outbox_events`,
**dans la même transaction** que le changement de statut, puis publiés par `OutboxRelay`. Les contrats ne changent pas :
exchange `skillswap.events`, mêmes routing keys, mêmes champs, mêmes `eventId` (`exchange-completed-{id}`,
`exchange-cancelled-{id}`), repris aussi dans la propriété AMQP `messageId`.

- **Publication :** un événement n'est marqué `PUBLISHED` que si RabbitMQ le confirme **et** l'a routé vers au moins
  une file. Sinon (broker arrêté, exchange absent, aucune file liée, confirmation non reçue en 5 s), il reste `PENDING`.
- **Nouveaux essais :** après 5 s, 10 s, 20 s… puis toutes les 10 minutes, sans limite. Le relais passe toutes les
  2 secondes, et juste après chaque commit.
- **Plusieurs instances :** chaque relais réserve ses lignes (`FOR UPDATE SKIP LOCKED`, réservation de 30 s). Un relais
  arrêté en cours de route est remplacé quand sa réservation expire.
- **Doublons :** un même `eventId` n'est enregistré qu'une fois. Un message peut toutefois être reçu deux fois
  (confirmation perdue) : credit-service et recommendation-service l'ignorent grâce à son `eventId`.
- **Anciens échanges :** aucun événement n'est créé pour eux.
- **Purge :** les événements publiés depuis plus de 30 jours sont supprimés chaque nuit.
- **Suivi :** `GET /actuator/health` affiche `outbox` (événements en attente, âge du plus ancien).

La table est créée au démarrage (`ddl-auto=update`). Script équivalent, relançable sans risque :

```powershell
& "$pg\psql.exe" -X -h localhost -U postgres -d skillswap_exchange_db -v ON_ERROR_STOP=1 -f sql/V003__outbox_events.sql
```

Consulter les événements en attente :

```sql
SELECT event_id, routing_key, attempts, next_attempt_at, last_error
FROM outbox_events WHERE status = 'PENDING' ORDER BY id;
```

Relancer tout de suite après avoir corrigé une panne (sinon, le relais réessaie seul) :

```sql
UPDATE outbox_events SET next_attempt_at = now() WHERE status = 'PENDING';
```

### Files des consommateurs

Avant chaque publication, et donc à chaque nouvel essai, le relais déclare ce dont l'événement a besoin
(`RabbitTopology`) : l'exchange `skillswap.events`, puis les files de ses consommateurs avec leurs bindings.
Ainsi, aucun message n'est perdu si un consommateur n'a encore jamais démarré, quel que soit l'ordre de démarrage.

| Événement | Files déclarées, à l'identique des consommateurs |
|---|---|
| `exchange.cancelled` | `credit-service.queue` (durable, `x-dead-letter-exchange=credit-service.dlx`, `x-dead-letter-routing-key=credit-service.dead`), `credit-service.dlx` (direct, durable), `credit-service.dlq` (durable) |
| `exchange.completed` | les mêmes, plus `recommendation.exchange.queue` (durable, sans argument) |

- Une déclaration identique ne change rien : aucune file n'est modifiée, vidée ni supprimée.
- Si une déclaration échoue (broker injoignable, file existante avec d'autres arguments), l'événement **n'est pas
  publié** : il reste `PENDING` dans PostgreSQL avec l'erreur dans `last_error`, et `/actuator/health` passe `outbox`
  à `DOWN` avec `topologyErrors`. Les opérations métier continuent normalement.
- Une file supprimée à la main est recréée avant la publication suivante.

**Couplage introduit :** exchange-service connaît les noms et arguments des files de credit-service
(`config/RabbitConfig.java`) et de recommendation-service (`app/rabbitmq.py`). Si l'un d'eux les change,
`RabbitTopology` doit être mis à jour, sinon ses événements resteront en attente (erreur `PRECONDITION_FAILED`).

**Limites des consommateurs** (non modifiés) :

- credit-service est idempotent : `eventId` enregistré dans `processed_event` dans la même transaction que le
  mouvement de crédits, réservation verrouillée. Après 3 échecs, un message n'est probablement pas déplacé vers
  `credit-service.dlq` (acquittement manuel) et reste bloqué jusqu'au redémarrage du service.
- recommendation-service est idempotent en pratique (`MERGE … {exchangeId}` dans Neo4j), mais sa mémoire des
  `eventId` est perdue au redémarrage, et un message est remis en file sans fin si Neo4j est en panne.
- Un consommateur jamais démarré accumule ses messages dans sa file.

## Tests

```powershell
.\mvnw.cmd test
```

Les tests `contextLoads` ont besoin de PostgreSQL et de `DB_PASSWORD`. `ExchangeConcurrencyTest`,
`ParticipantDatabaseTest` et `OutboxDatabaseTest` sont ignorés par défaut. Ils demandent une base **réservée aux tests**,
dont le nom contient « test » ; ils y recréent l'index et les tables `participants` et `outbox_events` :

```powershell
& "$pg\createdb.exe" -h localhost -U postgres skillswap_exchange_test
$env:EXCHANGE_TEST_DB_URL = "jdbc:postgresql://localhost:5432/skillswap_exchange_test"
$env:EXCHANGE_TEST_DB_PASSWORD = "<mot de passe PostgreSQL>"
.\mvnw.cmd test "-Dtest=ExchangeConcurrencyTest,ParticipantDatabaseTest,OutboxDatabaseTest"
```

`OutboxRabbitTest` publie réellement vers RabbitMQ, dans un vhost **réservé aux tests** (nom contenant « test »).
Les pannes sont simulées par un proxy TCP interne au test : le broker n'est jamais arrêté. Crée le vhost, lance le
test avec la base de test ci-dessus, puis supprime le vhost :

```powershell
$api = "http://localhost:15672/api"; $vh = "skillswap-outbox-test"; $cred = Get-Credential guest
Invoke-RestMethod -Method Put "$api/vhosts/$vh" -Credential $cred -ContentType "application/json" -Body "{}"
Invoke-RestMethod -Method Put "$api/permissions/$vh/guest" -Credential $cred -ContentType "application/json" `
  -Body '{"configure":".*","write":".*","read":".*"}'
$env:EXCHANGE_TEST_RABBIT_VHOST = $vh
.\mvnw.cmd test "-Dtest=OutboxRabbitTest"
Invoke-RestMethod -Method Delete "$api/vhosts/$vh" -Credential $cred
```
