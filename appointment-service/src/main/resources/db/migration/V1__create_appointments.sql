-- V1: initial appointments table
-- Flyway runs this once; Hibernate is set to ddl-auto=validate so it never touches DDL.

CREATE TABLE appointments (
    id         UUID        PRIMARY KEY,
    patient_id UUID        NOT NULL,
    doctor_id  UUID        NOT NULL,
    slot_start TIMESTAMPTZ NOT NULL,
    status     VARCHAR(20) NOT NULL,
    fee_cents  BIGINT      NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Partial unique index: only one BOOKED row per (doctor, slot).
-- Cancelled rows are excluded, so a cancelled slot can be rebooked.
-- PostgreSQL evaluates the WHERE clause per-row during INSERT/UPDATE,
-- so this is enforced atomically without an application-level lock.
CREATE UNIQUE INDEX uq_doctor_slot_booked
    ON appointments (doctor_id, slot_start)
    WHERE status = 'BOOKED';
