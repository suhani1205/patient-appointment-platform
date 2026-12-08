-- V2: transactional outbox table
-- The relay reads from this table and forwards events to Kafka.
-- Flyway runs migrations in version order; Hibernate remains on ddl-auto=validate.

CREATE TABLE outbox_events (
    id            UUID         PRIMARY KEY,
    aggregate_id  UUID         NOT NULL,
    event_type    VARCHAR(50)  NOT NULL,
    partition_key VARCHAR(255) NOT NULL,
    payload       TEXT         NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at  TIMESTAMPTZ,                          -- NULL = not yet delivered
    attempts      INT          NOT NULL DEFAULT 0
);

-- Partial index: only un-published rows are indexed.
-- The relay's WHERE published_at IS NULL predicate hits this index directly,
-- keeping the scan tiny even after millions of rows have been published.
CREATE INDEX idx_outbox_unpublished
    ON outbox_events (created_at)
    WHERE published_at IS NULL;
