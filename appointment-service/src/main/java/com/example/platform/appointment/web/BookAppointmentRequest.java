package com.example.platform.appointment.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Instant;
import java.util.UUID;

public record BookAppointmentRequest(

        @NotNull(message = "patientId is required")
        UUID patientId,

        @NotNull(message = "doctorId is required")
        UUID doctorId,

        @NotNull(message = "slotStart is required")
        Instant slotStart,

        @Positive(message = "feeCents must be positive")
        long feeCents
) {}
