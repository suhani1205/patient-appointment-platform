package com.example.platform.appointment.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "appointments")
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "patient_id", nullable = false, updatable = false)
    private UUID patientId;

    @Column(name = "doctor_id", nullable = false, updatable = false)
    private UUID doctorId;

    @Column(name = "slot_start", nullable = false, updatable = false)
    private Instant slotStart;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AppointmentStatus status;

    @Column(name = "fee_cents", nullable = false, updatable = false)
    private long feeCents;

    /**
     * Incremented by Hibernate on every UPDATE; guards against lost updates
     * when two concurrent requests race to cancel the same appointment.
     */
    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        this.createdAt = Instant.now();
    }

    // ── factory ───────────────────────────────────────────────────────────────

    public static Appointment book(UUID patientId, UUID doctorId, Instant slotStart, long feeCents) {
        Appointment a = new Appointment();
        a.patientId = patientId;
        a.doctorId  = doctorId;
        a.slotStart = slotStart;
        a.feeCents  = feeCents;
        a.status    = AppointmentStatus.BOOKED;
        return a;
    }

    // ── behaviour ─────────────────────────────────────────────────────────────

    public void cancel() {
        this.status = AppointmentStatus.CANCELLED;
    }

    // ── accessors ─────────────────────────────────────────────────────────────

    public UUID getId()                   { return id; }
    public UUID getPatientId()            { return patientId; }
    public UUID getDoctorId()             { return doctorId; }
    public Instant getSlotStart()         { return slotStart; }
    public AppointmentStatus getStatus()  { return status; }
    public long getFeeCents()             { return feeCents; }
    public long getVersion()              { return version; }
    public Instant getCreatedAt()         { return createdAt; }
}
