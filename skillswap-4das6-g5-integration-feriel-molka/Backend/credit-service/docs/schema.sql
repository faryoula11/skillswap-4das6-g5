-- Base dédiée au Credit Service (MySQL 8)
CREATE DATABASE IF NOT EXISTS credit_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE credit_db;

CREATE TABLE wallet (
    id            BIGINT         NOT NULL AUTO_INCREMENT,
    user_id       VARCHAR(64)    NOT NULL,                 -- référence logique vers User Service (sub du JWT)
    balance       DECIMAL(10,2)  NOT NULL DEFAULT 0.00,
    total_earned  DECIMAL(10,2)  NOT NULL DEFAULT 0.00,
    total_spent   DECIMAL(10,2)  NOT NULL DEFAULT 0.00,
    status        VARCHAR(20)    NOT NULL DEFAULT 'ACTIVE', -- ACTIVE | FROZEN | CLOSED
    version       BIGINT         NOT NULL DEFAULT 0,        -- verrouillage optimiste
    created_at    DATETIME       NOT NULL,
    updated_at    DATETIME       NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_wallet_user (user_id),
    CONSTRAINT chk_wallet_balance CHECK (balance >= 0)       -- RG2 : jamais négatif
) ENGINE=InnoDB;

CREATE TABLE credit_transaction (
    id             BIGINT         NOT NULL AUTO_INCREMENT,
    wallet_id      BIGINT         NOT NULL,
    exchange_id    BIGINT         NULL,                      -- référence logique vers Exchange Service
    type           VARCHAR(30)    NOT NULL,                  -- WELCOME_BONUS | HOLD | TRANSFER_IN | TRANSFER_OUT | REFUND | ADMIN_ADJUSTMENT
    amount         DECIMAL(10,2)  NOT NULL,
    balance_after  DECIMAL(10,2)  NOT NULL,
    status         VARCHAR(20)    NOT NULL,                  -- PENDING | COMPLETED | CANCELLED
    description    VARCHAR(255)   NULL,
    created_at     DATETIME       NOT NULL,
    PRIMARY KEY (id),
    KEY idx_tx_wallet (wallet_id, created_at),
    KEY idx_tx_exchange (exchange_id),
    CONSTRAINT fk_tx_wallet FOREIGN KEY (wallet_id) REFERENCES wallet(id),
    CONSTRAINT chk_tx_amount CHECK (amount > 0)
) ENGINE=InnoDB;

CREATE TABLE credit_hold (
    id                  BIGINT         NOT NULL AUTO_INCREMENT,
    exchange_id         BIGINT         NOT NULL,
    learner_wallet_id   BIGINT         NOT NULL,
    provider_wallet_id  BIGINT         NOT NULL,
    amount              DECIMAL(10,2)  NOT NULL,
    status              VARCHAR(20)    NOT NULL DEFAULT 'HELD', -- HELD | RELEASED | REFUNDED
    created_at          DATETIME       NOT NULL,
    resolved_at         DATETIME       NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_hold_exchange (exchange_id),                 -- un seul hold par échange (RG4)
    CONSTRAINT fk_hold_learner  FOREIGN KEY (learner_wallet_id)  REFERENCES wallet(id),
    CONSTRAINT fk_hold_provider FOREIGN KEY (provider_wallet_id) REFERENCES wallet(id),
    CONSTRAINT chk_hold_amount CHECK (amount > 0),
    CONSTRAINT chk_hold_parties CHECK (learner_wallet_id <> provider_wallet_id)  -- RG5
) ENGINE=InnoDB;

CREATE TABLE processed_event (
    event_id      VARCHAR(64)  NOT NULL,                    -- idempotence : eventId déjà traité = ignoré
    event_type    VARCHAR(60)  NOT NULL,
    processed_at  DATETIME     NOT NULL,
    PRIMARY KEY (event_id)
) ENGINE=InnoDB;
