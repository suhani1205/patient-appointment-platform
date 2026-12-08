package com.example.platform.notification.service;

import com.example.platform.notification.domain.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingNotificationSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingNotificationSender.class);

    @Override
    public void send(Notification notification) {
        log.info("[NOTIFICATION] patientId={} type={} appointmentId={} | {}",
                notification.getPatientId(),
                notification.getType(),
                notification.getAppointmentId(),
                notification.getMessage());
    }
}
