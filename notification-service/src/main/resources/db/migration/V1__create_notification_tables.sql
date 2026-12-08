-- V1: idempotency table + notifications output table

-- Stores the ID of every event we have successfully processed.
-- existsById() on this table is the idempotency check in NotificationService.
CREATE TABLE processed_events (
    event_id     UUID        PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- One row per notification sent to the patient.
-- event_id UNIQUE ensures we cannot save two notifications for the same event
-- even if the idempotency check races (last-line-of-defence constraint).
CREATE TABLE notifications (
    id             UUID        PRIMARY KEY,
    event_id       UUID        NOT NULL UNIQUE,
    appointment_id UUID        NOT NULL,
    patient_id     UUID        NOT NULL,
    type           VARCHAR(50) NOT NULL,
    message        TEXT        NOT NULL,
    sent_at        TIMESTAMPTZ
);

CREATE INDEX idx_notifications_patient ON notifications (patient_id);
