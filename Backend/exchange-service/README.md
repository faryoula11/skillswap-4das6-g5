# exchange-service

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

## Tests

```powershell
.\mvnw.cmd test
```

Les tests `contextLoads` ont besoin de PostgreSQL et de `DB_PASSWORD`. Le test des demandes simultanées
(`ExchangeConcurrencyTest`) est ignoré par défaut. Il demande une base **réservée aux tests**, dont le nom contient
« test » ; il y supprime et recrée l'index :

```powershell
& "$pg\createdb.exe" -h localhost -U postgres skillswap_exchange_test
$env:EXCHANGE_TEST_DB_URL = "jdbc:postgresql://localhost:5432/skillswap_exchange_test"
$env:EXCHANGE_TEST_DB_PASSWORD = "<mot de passe PostgreSQL>"
.\mvnw.cmd test "-Dtest=ExchangeConcurrencyTest"
```
