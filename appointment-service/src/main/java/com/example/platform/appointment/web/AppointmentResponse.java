package com.example.platform.appointment.web;

import com.example.platform.appointment.domain.Appointment;

import java.time.Instant;
import java.util.UUID;

public record AppointmentResponse(
        UUID id,
        UUID patientId,
        UUID doctorId,
        Instant slotStart,
        String status,
        long feeCents,
        long version,
        Instant createdAt
) {
    public static AppointmentResponse from(Appointment a) {
        return new AppointmentResponse(
                a.getId(),
                a.getPatientId(),
                a.getDoctorId(),
                a.getSlotStart(),
                a.getStatus().name(),
                a.getFeeCents(),
                a.getVersion(),
                a.getCreatedAt()
        );
    }
}
