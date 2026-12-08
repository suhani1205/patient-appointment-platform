-- V1: idempotency table + invoices

CREATE TABLE processed_events (
    event_id     UUID        PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE invoices (
    id             UUID        PRIMARY KEY,
    appointment_id UUID        NOT NULL UNIQUE,
    patient_id     UUID        NOT NULL,
    amount_cents   BIGINT      NOT NULL,
    status         VARCHAR(10) NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL,
    updated_at     TIMESTAMPTZ NOT NULL,
    version        BIGINT      NOT NULL DEFAULT 0
);

CREATE INDEX idx_invoices_patient ON invoices (patient_id);
