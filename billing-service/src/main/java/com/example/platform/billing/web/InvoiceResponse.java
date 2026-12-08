package com.example.platform.billing.web;

import com.example.platform.billing.domain.Invoice;

import java.time.Instant;
import java.util.UUID;

public record InvoiceResponse(
        UUID   id,
        UUID   appointmentId,
        UUID   patientId,
        long   amountCents,
        String status,
        Instant createdAt,
        Instant updatedAt,
        long   version
) {
    public static InvoiceResponse from(Invoice inv) {
        return new InvoiceResponse(
                inv.getId(), inv.getAppointmentId(), inv.getPatientId(),
                inv.getAmountCents(), inv.getStatus().name(),
                inv.getCreatedAt(), inv.getUpdatedAt(), inv.getVersion());
    }
}
