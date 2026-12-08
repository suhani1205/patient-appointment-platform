package com.example.platform.billing.service;

import com.example.platform.billing.domain.*;
import com.example.platform.common.event.AppointmentEvent;
import com.example.platform.common.event.AppointmentEventType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Service
@Transactional
public class BillingService {

    private static final Logger log = LoggerFactory.getLogger(BillingService.class);

    private final ProcessedEventRepository processedRepo;
    private final InvoiceRepository        invoiceRepo;
    private final Clock                    clock;

    public BillingService(ProcessedEventRepository processedRepo,
                          InvoiceRepository invoiceRepo,
                          Clock clock) {
        this.processedRepo = processedRepo;
        this.invoiceRepo   = invoiceRepo;
        this.clock         = clock;
    }

    /**
     * Handles an appointment event with idempotent, transactional processing.
     *
     * <ul>
     *   <li>BOOKED → create a PENDING invoice (skip if one already exists for this appointment).</li>
     *   <li>CANCELLED → void the existing invoice; throw {@link InvoiceNotFoundException} if
     *       none exists so the error handler retries and eventually routes to the DLT.</li>
     * </ul>
     *
     * <p>The {@code processed_events} row is saved <em>only</em> after a successful action.
     * If an exception is thrown (e.g. {@link InvoiceNotFoundException}), the transaction rolls
     * back — the event is not marked processed and will be retried.
     */
    public void handle(AppointmentEvent event) {
        if (processedRepo.existsById(event.eventId())) {
            log.debug("Billing: event {} already processed — skipping", event.eventId());
            return;
        }

        switch (event.eventType()) {
            case APPOINTMENT_SCHEDULED -> handleBooked(event);
            case APPOINTMENT_CANCELLED -> handleCancelled(event);  // may throw → no processedEvent saved
            default -> log.debug("Billing: ignoring event type {}", event.eventType());
        }

        processedRepo.save(ProcessedEvent.of(event.eventId(), clock));
    }

    // ── private helpers ───────────────────────────────────────────────────────

    private void handleBooked(AppointmentEvent event) {
        if (invoiceRepo.existsByAppointmentId(event.appointmentId())) {
            log.debug("Invoice already exists for appointment {} — skipping duplicate BOOKED",
                    event.appointmentId());
            return;  // processedEvent saved by caller
        }
        Invoice invoice = Invoice.pending(event.appointmentId(), event.patientId(),
                event.feeCents(), clock);
        invoiceRepo.save(invoice);
        log.info("Created PENDING invoice for appointment {}", event.appointmentId());
    }

    private void handleCancelled(AppointmentEvent event) {
        Invoice invoice = invoiceRepo.findByAppointmentId(event.appointmentId())
                .orElseThrow(() -> new InvoiceNotFoundException(event.appointmentId()));
        invoice.voidInvoice(clock);
        // Hibernate dirty-check flushes the status update at commit.
        log.info("Voided invoice for appointment {}", event.appointmentId());
    }
}
