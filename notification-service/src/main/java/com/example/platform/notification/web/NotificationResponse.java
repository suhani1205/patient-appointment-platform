package com.example.platform.notification.web;

import com.example.platform.notification.domain.Notification;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        UUID eventId,
        UUID appointmentId,
        UUID patientId,
        String type,
        String message,
        Instant sentAt
) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getEventId(),
                n.getAppointmentId(),
                n.getPatientId(),
                n.getType(),
                n.getMessage(),
                n.getSentAt()
        );
    }
}
