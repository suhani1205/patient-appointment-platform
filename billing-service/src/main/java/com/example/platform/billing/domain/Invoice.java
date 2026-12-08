package com.example.platform.billing.domain;

import jakarta.persistence.*;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "invoices")
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "appointment_id", nullable = false, unique = true, updatable = false)
    private UUID appointmentId;

    @Column(name = "patient_id", nullable = false, updatable = false)
    private UUID patientId;

    @Column(name = "amount_cents", nullable = false, updatable = false)
    private long amountCents;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private InvoiceStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    // ── factory ───────────────────────────────────────────────────────────────

    public static Invoice pending(UUID appointmentId, UUID patientId, long amountCents, Clock clock) {
        Invoice inv   = new Invoice();
        inv.appointmentId = appointmentId;
        inv.patientId     = patientId;
        inv.amountCents   = amountCents;
        inv.status        = InvoiceStatus.PENDING;
        inv.createdAt     = Instant.now(clock);
        inv.updatedAt     = inv.createdAt;
        return inv;
    }

    // ── behaviour ─────────────────────────────────────────────────────────────

    public void voidInvoice(Clock clock) {
        this.status    = InvoiceStatus.VOID;
        this.updatedAt = Instant.now(clock);
    }

    // ── accessors ─────────────────────────────────────────────────────────────

    public UUID          getId()            { return id; }
    public UUID          getAppointmentId() { return appointmentId; }
    public UUID          getPatientId()     { return patientId; }
    public long          getAmountCents()   { return amountCents; }
    public InvoiceStatus getStatus()        { return status; }
    public Instant       getCreatedAt()     { return createdAt; }
    public Instant       getUpdatedAt()     { return updatedAt; }
    public long          getVersion()       { return version; }
}
