CREATE TABLE payment (
    id            uuid PRIMARY KEY,
    reference     varchar(64)    NOT NULL,
    amount        numeric(19, 4) NOT NULL,
    currency      varchar(3)     NOT NULL,
    status        varchar(16)    NOT NULL,
    last_event_at timestamptz,
    created_at    timestamptz    NOT NULL,
    updated_at    timestamptz    NOT NULL,
    version       bigint         NOT NULL DEFAULT 0,
    CONSTRAINT uq_payment_reference UNIQUE (reference)
);

CREATE TABLE webhook_inbox (
    id          uuid PRIMARY KEY,
    provider    varchar(32)  NOT NULL,
    event_id    varchar(128) NOT NULL,
    payload     text         NOT NULL,
    outcome     varchar(16)  NOT NULL,
    received_at timestamptz  NOT NULL,
    CONSTRAINT uq_webhook_inbox_provider_event UNIQUE (provider, event_id)
);

CREATE TABLE outbox_event (
    id              uuid PRIMARY KEY,
    aggregate_id    varchar(64)  NOT NULL,
    event_type      varchar(64)  NOT NULL,
    payload         text         NOT NULL,
    created_at      timestamptz  NOT NULL,
    published_at    timestamptz,
    attempts        int          NOT NULL DEFAULT 0,
    next_attempt_at timestamptz  NOT NULL,
    last_error      varchar(512)
);

CREATE INDEX idx_outbox_event_pending ON outbox_event (next_attempt_at) WHERE published_at IS NULL;
