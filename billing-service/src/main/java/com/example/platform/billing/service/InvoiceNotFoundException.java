package com.example.platform.billing.service;

import java.util.UUID;

/**
 * Thrown when a CANCELLED event arrives but no invoice exists for the appointment.
 *
 * <p>This is <em>retryable</em>: it is NOT listed in
 * {@code DefaultErrorHandler.addNotRetryableExceptions()}. After exhausting retries
 * the message lands on the DLT for operator investigation — a missing invoice likely
 * signals a data-consistency bug that needs manual repair, not silent discard.
 */
public class InvoiceNotFoundException extends RuntimeException {

    public InvoiceNotFoundException(UUID appointmentId) {
        super("No invoice found for appointment: " + appointmentId);
    }
}
