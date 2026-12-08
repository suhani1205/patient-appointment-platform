package com.example.platform.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable record representing a single domain event raised by the appointment aggregate.
 *
 * @param eventId       unique identifier for this event envelope
 * @param eventType     what happened
 * @param appointmentId the aggregate that raised the event
 * @param patientId     patient involved in the appointment
 * @param doctorId      doctor involved in the appointment
 * @param slotStart     UTC start time of the appointment slot
 * @param feeCents      agreed fee in the smallest currency unit (e.g. cents)
 * @param occurredAt    wall-clock instant when the event was produced
 */
public record AppointmentEvent(
        UUID eventId,
        AppointmentEventType eventType,
        UUID appointmentId,
        UUID patientId,
        UUID doctorId,
        Instant slotStart,
        long feeCents,
        Instant occurredAt
) {}
