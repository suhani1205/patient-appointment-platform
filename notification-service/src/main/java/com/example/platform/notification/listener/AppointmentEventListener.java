package com.example.platform.notification.listener;

import com.example.platform.common.codec.EventCodec;
import com.example.platform.common.event.AppointmentEvent;
import com.example.platform.common.event.Topics;
import com.example.platform.notification.service.NotificationService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class AppointmentEventListener {

    private final EventCodec codec;
    private final NotificationService notificationService;

    public AppointmentEventListener(EventCodec codec, NotificationService notificationService) {
        this.codec               = codec;
        this.notificationService = notificationService;
    }

    /**
     * Receives raw JSON from the appointment-events topic.
     *
     * <p>Decoding is intentionally outside {@link NotificationService} so that
     * {@code InvalidEventException} (malformed JSON) propagates to the error handler
     * before the transaction starts — the handler then routes it straight to the DLT
     * without any retry, since re-trying malformed bytes will never succeed.
     */
    @KafkaListener(topics = Topics.APPOINTMENT_EVENTS, groupId = "notification-service")
    public void onMessage(String payload) {
        AppointmentEvent event = codec.decode(payload.getBytes(StandardCharsets.UTF_8));
        notificationService.handle(event);
    }
}
