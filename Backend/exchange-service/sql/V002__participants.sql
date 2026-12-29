-- V002 : noms des participants, copies depuis leur propre JWT. Keycloak reste la reference.
-- Relancable sans risque : ne modifie ni les echanges, ni une table participants deja creee.
-- (Texte sans accents : compatible avec tout encodage client.)
-- Retour arriere : DROP TABLE participants;

CREATE TABLE IF NOT EXISTS participants (
    keycloak_id varchar(255) NOT NULL,
    first_name  varchar(255),
    last_name   varchar(255),
    updated_at  timestamp(6) with time zone NOT NULL,
    PRIMARY KEY (keycloak_id)
);
