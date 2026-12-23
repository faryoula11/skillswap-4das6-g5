-- V001 : un seul echange PENDING ou ACCEPTED par apprenant, formateur et competence.
-- Lancer d'abord diagnostic-doublons.sql (voir README.md).
-- Aucune donnee n'est modifiee : s'il reste un doublon, le script s'arrete sans rien creer.
-- Retour arriere : DROP INDEX uk_exchange_actif;

BEGIN;

-- Abandonne plutot que d'attendre si une autre transaction occupe la table
SET LOCAL lock_timeout = '5s';

-- Bloque les ecritures entre le controle et la creation de l'index ; les lectures restent possibles
LOCK TABLE exchanges IN SHARE MODE;

DO $$
DECLARE
    groupes bigint;
BEGIN
    SELECT count(*) INTO groupes
    FROM (
        SELECT 1
        FROM exchanges
        WHERE status IN ('PENDING', 'ACCEPTED')
          AND requester_keycloak_id IS NOT NULL
          AND receiver_keycloak_id IS NOT NULL
        GROUP BY requester_keycloak_id, receiver_keycloak_id, skill_id
        HAVING count(*) > 1
    ) doublons;

    IF groupes > 0 THEN
        RAISE EXCEPTION 'V001 annulee : % groupe(s) de doublons actifs. Voir diagnostic-doublons.sql.', groupes;
    END IF;
END
$$;

-- Le nom est utilise par ExchangeService pour repondre 409
CREATE UNIQUE INDEX uk_exchange_actif
    ON exchanges (requester_keycloak_id, receiver_keycloak_id, skill_id)
    WHERE status IN ('PENDING', 'ACCEPTED')
      AND requester_keycloak_id IS NOT NULL
      AND receiver_keycloak_id IS NOT NULL;

COMMIT;
