package com.example.platform.appointment.outbox;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_events")
public class OutboxEvent {

    /** Same UUID as AppointmentEvent.eventId — ties the outbox row to the domain event. */
    @Id
    private UUID id;

    /** appointmentId — the aggregate that produced the event. */
    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private UUID aggregateId;

    @Column(name = "event_type", nullable = false, updatable = false, length = 50)
    private String eventType;

    /** patientId.toString() — used as the Kafka message key to co-locate patient events. */
    @Column(name = "partition_key", nullable = false, updatable = false)
    private String partitionKey;

    /** Fully serialised AppointmentEvent JSON — no re-serialisation needed in the relay. */
    @Column(nullable = false, updatable = false, columnDefinition = "text")
    private String payload;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Null until the relay successfully delivers the event to Kafka. */
    @Column(name = "published_at")
    private Instant publishedAt;

    /** Incremented each time the relay fails to deliver; aids alerting/dead-letter logic. */
    @Column(nullable = false)
    private int attempts;

    @PrePersist
    void prePersist() {
        createdAt = Instant.now();
    }

    // ── factory ───────────────────────────────────────────────────────────────

    public static OutboxEvent of(UUID eventId, UUID aggregateId,
                                 String eventType, String partitionKey, String payload) {
        OutboxEvent e = new OutboxEvent();
        e.id           = eventId;
        e.aggregateId  = aggregateId;
        e.eventType    = eventType;
        e.partitionKey = partitionKey;
        e.payload      = payload;
        e.attempts     = 0;
        return e;
    }

    // ── behaviour ─────────────────────────────────────────────────────────────

    public void markPublished() {
        this.publishedAt = Instant.now();
    }

    public void incrementAttempts() {
        this.attempts++;
    }

    // ── accessors ─────────────────────────────────────────────────────────────

    public UUID getId()            { return id; }
    public UUID getAggregateId()   { return aggregateId; }
    public String getEventType()   { return eventType; }
    public String getPartitionKey(){ return partitionKey; }
    public String getPayload()     { return payload; }
    public Instant getCreatedAt()  { return createdAt; }
    public Instant getPublishedAt(){ return publishedAt; }
    public int getAttempts()       { return attempts; }
}
