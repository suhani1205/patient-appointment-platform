package com.example.platform.appointment.service;

import com.example.platform.appointment.domain.Appointment;
import com.example.platform.appointment.domain.AppointmentRepository;
import com.example.platform.appointment.domain.AppointmentStatus;
import com.example.platform.appointment.outbox.OutboxWriter;
import com.example.platform.appointment.service.exception.AppointmentNotFoundException;
import com.example.platform.appointment.service.exception.SlotUnavailableException;
import com.example.platform.common.event.AppointmentEvent;
import com.example.platform.common.event.AppointmentEventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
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
class AppointmentServiceTest {

    @Mock AppointmentRepository repository;
    @Mock OutboxWriter          outboxWriter;

    private static final Instant FIXED_NOW   = Instant.parse("2026-06-01T10:00:00Z");
    private static final Clock   FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    private AppointmentService service;

    // ── shared fixtures ───────────────────────────────────────────────────────

    private static final UUID APPT_ID   = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final UUID PATIENT_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000002");
    private static final UUID DOCTOR_ID  = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000003");
    private static final Instant SLOT    = Instant.parse("2027-01-15T09:00:00Z");
    private static final long FEE        = 5000L;

    @BeforeEach
    void setUp() {
        service = new AppointmentService(repository, outboxWriter, FIXED_CLOCK);
    }

    // ── book ──────────────────────────────────────────────────────────────────

    @Test
    void book_savesAppointmentAndWritesBookedOutboxEvent() {
        when(repository.existsByDoctorIdAndSlotStartAndStatus(
                DOCTOR_ID, SLOT, AppointmentStatus.BOOKED)).thenReturn(false);

        Appointment saved = bookedAppt();
        when(repository.saveAndFlush(any())).thenReturn(saved);

        service.book(cmd());

        verify(repository).saveAndFlush(any(Appointment.class));
        var captor = ArgumentCaptor.forClass(AppointmentEvent.class);
        verify(outboxWriter).write(captor.capture());
        assertThat(captor.getValue().eventType()).isEqualTo(AppointmentEventType.APPOINTMENT_SCHEDULED);
        assertThat(captor.getValue().appointmentId()).isEqualTo(APPT_ID);
        assertThat(captor.getValue().occurredAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void book_takenSlot_throwsSlotUnavailableAndWritesNoEvent() {
        when(repository.existsByDoctorIdAndSlotStartAndStatus(
                DOCTOR_ID, SLOT, AppointmentStatus.BOOKED)).thenReturn(true);

        assertThatThrownBy(() -> service.book(cmd()))
                .isInstanceOf(SlotUnavailableException.class);

        verify(outboxWriter, never()).write(any());
    }

    @Test
    void book_dataIntegrityViolation_becomesSlotUnavailableAndWritesNoEvent() {
        when(repository.existsByDoctorIdAndSlotStartAndStatus(
                DOCTOR_ID, SLOT, AppointmentStatus.BOOKED)).thenReturn(false);
        when(repository.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("unique constraint"));

        assertThatThrownBy(() -> service.book(cmd()))
                .isInstanceOf(SlotUnavailableException.class);

        verify(outboxWriter, never()).write(any());
    }

    // ── cancel ────────────────────────────────────────────────────────────────

    @Test
    void cancel_writesAppointmentCancelledEvent() {
        Appointment appt = bookedAppt();
        when(repository.findById(APPT_ID)).thenReturn(Optional.of(appt));

        service.cancel(APPT_ID);

        var captor = ArgumentCaptor.forClass(AppointmentEvent.class);
        verify(outboxWriter).write(captor.capture());
        assertThat(captor.getValue().eventType()).isEqualTo(AppointmentEventType.APPOINTMENT_CANCELLED);
        assertThat(captor.getValue().appointmentId()).isEqualTo(APPT_ID);
    }

    @Test
    void cancel_twice_writesOnlyOneOutboxEvent() {
        // The same Appointment object is returned both times; the first cancel() mutates
        // its status to CANCELLED in-memory, so the second call sees CANCELLED and throws.
        Appointment appt = bookedAppt();
        when(repository.findById(APPT_ID)).thenReturn(Optional.of(appt));

        service.cancel(APPT_ID);  // succeeds → outboxWriter called once

        assertThatThrownBy(() -> service.cancel(APPT_ID))
                .isInstanceOf(SlotUnavailableException.class);

        verify(outboxWriter, times(1)).write(any());
    }

    @Test
    void cancel_unknownId_throwsAppointmentNotFoundException() {
        when(repository.findById(APPT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancel(APPT_ID))
                .isInstanceOf(AppointmentNotFoundException.class);

        verify(outboxWriter, never()).write(any());
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private BookAppointmentCommand cmd() {
        return new BookAppointmentCommand(PATIENT_ID, DOCTOR_ID, SLOT, FEE);
    }

    /** Creates a BOOKED Appointment with a preset ID (simulates what the DB would return). */
    private Appointment bookedAppt() {
        Appointment a = Appointment.book(PATIENT_ID, DOCTOR_ID, SLOT, FEE);
        ReflectionTestUtils.setField(a, "id", APPT_ID);
        return a;
    }
}
