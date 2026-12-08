package com.example.platform.appointment.service;

import java.time.Instant;
import java.util.UUID;

public record BookAppointmentCommand(
        UUID patientId,
        UUID doctorId,
        Instant slotStart,
        long feeCents
) {}
