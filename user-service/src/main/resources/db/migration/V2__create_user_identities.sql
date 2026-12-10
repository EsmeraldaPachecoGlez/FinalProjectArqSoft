-- Vinculación única (iss, sub) -> user_id.
-- Permite que 'sub' sea un identificador externo del emisor; user_id sigue siendo el UUID interno.
-- La FK es DEFERRABLE para poder registrar la vinculación ANTES que el perfil dentro de la misma transacción:
-- así la unicidad de (issuer, subject) decide qué alta concurrente gana sin dejar perfiles huérfanos.
CREATE TABLE user_identities (
    issuer     VARCHAR(255) NOT NULL CHECK (length(issuer) > 0),
    subject    VARCHAR(255) NOT NULL CHECK (length(subject) > 0),
    user_id    UUID         NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_user_identities PRIMARY KEY (issuer, subject),
    -- Un usuario tiene como máximo una identidad por emisor.
    CONSTRAINT uq_user_identities_user_issuer UNIQUE (user_id, issuer),
    CONSTRAINT fk_user_identities_profile FOREIGN KEY (user_id)
        REFERENCES user_profiles (user_id) DEFERRABLE INITIALLY DEFERRED
);
