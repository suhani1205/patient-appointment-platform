package com.example.platform.notification.service;

import com.example.platform.common.event.AppointmentEvent;
import com.example.platform.common.event.AppointmentEventType;
import com.example.platform.notification.domain.Notification;
import com.example.platform.notification.domain.NotificationRepository;
import com.example.platform.notification.domain.ProcessedEvent;
import com.example.platform.notification.domain.ProcessedEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock ProcessedEventRepository processedRepo;
    @Mock NotificationRepository   notificationRepo;
    @Mock NotificationSender       sender;

    private static final Instant FIXED_NOW   = Instant.parse("2026-06-01T10:00:00Z");
    private static final Clock   FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private NotificationService service;

    private static final UUID EVENT_ID   = UUID.randomUUID();
    private static final UUID APPT_ID    = UUID.randomUUID();
    private static final UUID PATIENT_ID = UUID.randomUUID();
    private static final UUID DOCTOR_ID  = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new NotificationService(processedRepo, notificationRepo, sender, FIXED_CLOCK);
    }

    @Test
    void handle_newEvent_savesNotificationAndCallsSender() {
        when(processedRepo.existsById(EVENT_ID)).thenReturn(false);

        service.handle(scheduledEvent());

        // sender called
        verify(sender).send(any(Notification.class));

        // notification saved with correct fields and sentAt = FIXED_NOW
        var notifCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepo).save(notifCaptor.capture());
        Notification saved = notifCaptor.getValue();
        assertThat(saved.getEventId()).isEqualTo(EVENT_ID);
        assertThat(saved.getPatientId()).isEqualTo(PATIENT_ID);
        assertThat(saved.getType()).isEqualTo(AppointmentEventType.APPOINTMENT_SCHEDULED.name());
        assertThat(saved.getSentAt()).isEqualTo(FIXED_NOW);

        // processedEvent saved
        var processedCaptor = ArgumentCaptor.forClass(ProcessedEvent.class);
        verify(processedRepo).save(processedCaptor.capture());
        assertThat(processedCaptor.getValue().getEventId()).isEqualTo(EVENT_ID);
        assertThat(processedCaptor.getValue().getProcessedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void handle_duplicateEvent_skipsEverything() {
        when(processedRepo.existsById(EVENT_ID)).thenReturn(true);

        service.handle(scheduledEvent());

        verify(sender, never()).send(any());
        verify(notificationRepo, never()).save(any());
        verify(processedRepo, never()).save(any());
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private AppointmentEvent scheduledEvent() {
        return new AppointmentEvent(
                EVENT_ID,
                AppointmentEventType.APPOINTMENT_SCHEDULED,
                APPT_ID, PATIENT_ID, DOCTOR_ID,
                Instant.parse("2027-01-15T09:00:00Z"),
                5000L,
                FIXED_NOW);
    }
}
