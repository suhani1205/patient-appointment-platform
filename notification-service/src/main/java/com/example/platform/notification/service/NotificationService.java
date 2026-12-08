package com.example.platform.notification.service;

import com.example.platform.common.event.AppointmentEvent;
import com.example.platform.notification.domain.Notification;
import com.example.platform.notification.domain.NotificationRepository;
import com.example.platform.notification.domain.ProcessedEvent;
import com.example.platform.notification.domain.ProcessedEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
@Transactional
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final ProcessedEventRepository processedRepo;
    private final NotificationRepository   notificationRepo;
    private final NotificationSender       sender;
    private final Clock                    clock;

    public NotificationService(ProcessedEventRepository processedRepo,
                                NotificationRepository notificationRepo,
                                NotificationSender sender,
                                Clock clock) {
        this.processedRepo    = processedRepo;
        this.notificationRepo = notificationRepo;
        this.sender           = sender;
        this.clock            = clock;
    }

    public void handle(AppointmentEvent event) {
        if (processedRepo.existsById(event.eventId())) {
            log.debug("Event {} already processed — skipping", event.eventId());
            return;
        }

        Notification notification = Notification.create(
                event.eventId(), event.appointmentId(), event.patientId(),
                event.eventType().name(), buildMessage(event));

        sender.send(notification);
        notification.markSent(Instant.now(clock));

        notificationRepo.save(notification);
        processedRepo.save(ProcessedEvent.of(event.eventId(), clock));
    }

    private String buildMessage(AppointmentEvent event) {
        return switch (event.eventType()) {
            case APPOINTMENT_SCHEDULED ->
                    "Your appointment (id: %s) with doctor %s on %s has been booked."
                            .formatted(event.appointmentId(), event.doctorId(), event.slotStart());
            case APPOINTMENT_CANCELLED ->
                    "Your appointment (id: %s) with doctor %s on %s has been cancelled."
                            .formatted(event.appointmentId(), event.doctorId(), event.slotStart());
            case APPOINTMENT_RESCHEDULED ->
                    "Your appointment (id: %s) with doctor %s has been rescheduled to %s."
                            .formatted(event.appointmentId(), event.doctorId(), event.slotStart());
            case APPOINTMENT_COMPLETED ->
                    "Your appointment (id: %s) with doctor %s is now complete."
                            .formatted(event.appointmentId(), event.doctorId());
        };
    }
}
