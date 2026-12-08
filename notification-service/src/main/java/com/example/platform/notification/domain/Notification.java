package com.example.platform.notification.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Links back to the outbox event; UNIQUE enforces one notification per event. */
    @Column(name = "event_id", nullable = false, unique = true, updatable = false)
    private UUID eventId;

    @Column(name = "appointment_id", nullable = false, updatable = false)
    private UUID appointmentId;

    @Column(name = "patient_id", nullable = false, updatable = false)
    private UUID patientId;

    /** Mirrors AppointmentEventType name, e.g. APPOINTMENT_SCHEDULED. */
    @Column(nullable = false, updatable = false, length = 50)
    private String type;

    @Column(nullable = false, updatable = false, columnDefinition = "text")
    private String message;

    @Column(name = "sent_at")
    private Instant sentAt;

    // ── factory ───────────────────────────────────────────────────────────────

    public static Notification create(UUID eventId, UUID appointmentId,
                                      UUID patientId, String type, String message) {
        Notification n = new Notification();
        n.eventId       = eventId;
        n.appointmentId = appointmentId;
        n.patientId     = patientId;
        n.type          = type;
        n.message       = message;
        return n;
    }

    public void markSent(Instant instant) {
        this.sentAt = instant;
    }

    // ── accessors ─────────────────────────────────────────────────────────────

    public UUID getId()             { return id; }
    public UUID getEventId()        { return eventId; }
    public UUID getAppointmentId()  { return appointmentId; }
    public UUID getPatientId()      { return patientId; }
    public String getType()         { return type; }
    public String getMessage()      { return message; }
    public Instant getSentAt()      { return sentAt; }
}
