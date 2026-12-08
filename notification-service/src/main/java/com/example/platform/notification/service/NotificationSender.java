package com.example.platform.notification.service;

import com.example.platform.notification.domain.Notification;

public interface NotificationSender {

    /**
     * Delivers the notification to the patient via whatever channel this implementation uses.
     * Called inside the same transaction as the notification save, so an exception here
     * causes a rollback and the event will be retried by the error handler.
     */
    void send(Notification notification);
}
