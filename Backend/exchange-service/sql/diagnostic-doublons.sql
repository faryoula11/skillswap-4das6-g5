-- Diagnostic avant V001 : doublons d'echanges PENDING / ACCEPTED.
-- LECTURE SEULE : la transaction interdit toute ecriture. (Texte sans accents : compatible avec tout encodage client.)

BEGIN TRANSACTION READ ONLY;

-- 1. Vue d'ensemble : les echanges sans identifiants Keycloak ne sont pas couverts par l'index
SELECT '1. statuts' AS rapport, status, count(*) AS total,
       count(*) FILTER (WHERE requester_keycloak_id IS NULL OR receiver_keycloak_id IS NULL) AS sans_keycloak
FROM exchanges
GROUP BY status
ORDER BY status;

-- 2. Groupes en doublon : ce resultat doit etre VIDE avant de lancer V001
SELECT '2. doublons' AS rapport, requester_keycloak_id, receiver_keycloak_id, skill_id,
       count(*) AS total,
       count(*) FILTER (WHERE status = 'PENDING') AS pending,
       count(*) FILTER (WHERE status = 'ACCEPTED') AS accepted,
       array_agg(id ORDER BY created_at, id) AS exchange_ids
FROM exchanges
WHERE status IN ('PENDING', 'ACCEPTED')
  AND requester_keycloak_id IS NOT NULL
  AND receiver_keycloak_id IS NOT NULL
GROUP BY requester_keycloak_id, receiver_keycloak_id, skill_id
HAVING count(*) > 1
ORDER BY total DESC;

-- 3. Detail de chaque echange en doublon, avec ses seances, pour choisir lequel garder
SELECT '3. detail' AS rapport, e.id, e.skill_id, e.status, e.created_at,
       e.requester_keycloak_id, e.receiver_keycloak_id,
       (SELECT string_agg(s.id || ':' || s.status, ', ' ORDER BY s.id)
        FROM training_sessions s
        WHERE s.exchange_id = e.id) AS seances
FROM (
    SELECT x.*, count(*) OVER (PARTITION BY requester_keycloak_id, receiver_keycloak_id, skill_id) AS total
    FROM exchanges x
    WHERE status IN ('PENDING', 'ACCEPTED')
      AND requester_keycloak_id IS NOT NULL
      AND receiver_keycloak_id IS NOT NULL
) e
WHERE e.total > 1
ORDER BY e.requester_keycloak_id, e.receiver_keycloak_id, e.skill_id, e.created_at, e.id;

-- 4. Index existants : uk_exchange_actif apparait ici une fois V001 appliquee
SELECT '4. index' AS rapport, indexname, indexdef
FROM pg_indexes
WHERE tablename = 'exchanges'
ORDER BY indexname;

COMMIT;
