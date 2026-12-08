package com.example.platform.billing.service;

import com.example.platform.billing.domain.*;
import com.example.platform.common.event.AppointmentEvent;
import com.example.platform.common.event.AppointmentEventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BillingServiceTest {

    @Mock ProcessedEventRepository processedRepo;
    @Mock InvoiceRepository        invoiceRepo;

    private static final Instant FIXED_NOW   = Instant.parse("2026-06-01T10:00:00Z");
    private static final Clock   FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private BillingService service;

    private static final UUID EVENT_ID_1 = UUID.randomUUID();
    private static final UUID EVENT_ID_2 = UUID.randomUUID();
    private static final UUID APPT_ID    = UUID.randomUUID();
    private static final UUID PATIENT_ID = UUID.randomUUID();
    private static final UUID DOCTOR_ID  = UUID.randomUUID();
    private static final Instant SLOT    = Instant.parse("2027-01-15T09:00:00Z");
    private static final long FEE        = 5000L;

    @BeforeEach
    void setUp() {
        service = new BillingService(processedRepo, invoiceRepo, FIXED_CLOCK);
    }

    // ── BOOKED ────────────────────────────────────────────────────────────────

    @Test
    void handle_bookedEvent_createsPendingInvoice() {
        when(processedRepo.existsById(EVENT_ID_1)).thenReturn(false);
        when(invoiceRepo.existsByAppointmentId(APPT_ID)).thenReturn(false);

        service.handle(bookedEvent(EVENT_ID_1));

        var captor = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepo).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(InvoiceStatus.PENDING);
        assertThat(captor.getValue().getAppointmentId()).isEqualTo(APPT_ID);
        assertThat(captor.getValue().getPatientId()).isEqualTo(PATIENT_ID);
        assertThat(captor.getValue().getAmountCents()).isEqualTo(FEE);
        assertThat(captor.getValue().getCreatedAt()).isEqualTo(FIXED_NOW);
        verify(processedRepo).save(any(ProcessedEvent.class));
    }

    @Test
    void handle_secondBookedForSameAppointment_createsNoSecondInvoice() {
        when(processedRepo.existsById(EVENT_ID_2)).thenReturn(false);
        when(invoiceRepo.existsByAppointmentId(APPT_ID)).thenReturn(true); // already exists

        service.handle(bookedEvent(EVENT_ID_2));

        verify(invoiceRepo, never()).save(any(Invoice.class));
        // processedEvent IS saved so a third redelivery of this same event is also skipped
        verify(processedRepo).save(any(ProcessedEvent.class));
    }

    @Test
    void handle_duplicateBookedEvent_isSkipped() {
        when(processedRepo.existsById(EVENT_ID_1)).thenReturn(true);

        service.handle(bookedEvent(EVENT_ID_1));

        verify(invoiceRepo, never()).save(any());
        verify(processedRepo, never()).save(any());
    }

    // ── CANCELLED ─────────────────────────────────────────────────────────────

    @Test
    void handle_cancelledEvent_voidsExistingInvoice() {
        when(processedRepo.existsById(EVENT_ID_2)).thenReturn(false);
        Invoice invoice = pendingInvoice();
        when(invoiceRepo.findByAppointmentId(APPT_ID)).thenReturn(Optional.of(invoice));

        service.handle(cancelledEvent(EVENT_ID_2));

        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.VOID);
        assertThat(invoice.getUpdatedAt()).isEqualTo(FIXED_NOW);
        verify(processedRepo).save(any(ProcessedEvent.class));
    }

    @Test
    void handle_cancelledWithNoInvoice_throwsAndDoesNotMarkProcessed() {
        when(processedRepo.existsById(EVENT_ID_2)).thenReturn(false);
        when(invoiceRepo.findByAppointmentId(APPT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.handle(cancelledEvent(EVENT_ID_2)))
                .isInstanceOf(InvoiceNotFoundException.class)
                .hasMessageContaining(APPT_ID.toString());

        // transaction would roll back — processedRepo.save() is never reached
        verify(processedRepo, never()).save(any());
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private AppointmentEvent bookedEvent(UUID eventId) {
        return new AppointmentEvent(eventId, AppointmentEventType.APPOINTMENT_SCHEDULED,
                APPT_ID, PATIENT_ID, DOCTOR_ID, SLOT, FEE, FIXED_NOW);
    }

    private AppointmentEvent cancelledEvent(UUID eventId) {
        return new AppointmentEvent(eventId, AppointmentEventType.APPOINTMENT_CANCELLED,
                APPT_ID, PATIENT_ID, DOCTOR_ID, SLOT, FEE, FIXED_NOW);
    }

    private Invoice pendingInvoice() {
        Invoice inv = Invoice.pending(APPT_ID, PATIENT_ID, FEE, FIXED_CLOCK);
        ReflectionTestUtils.setField(inv, "id", UUID.randomUUID());
        return inv;
    }
}
