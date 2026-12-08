package com.example.platform.appointment.service;

import com.example.platform.appointment.domain.Appointment;
import com.example.platform.appointment.domain.AppointmentRepository;
import com.example.platform.appointment.domain.AppointmentStatus;
import com.example.platform.appointment.outbox.OutboxWriter;
import com.example.platform.appointment.service.exception.AppointmentNotFoundException;
import com.example.platform.appointment.service.exception.SlotUnavailableException;
import com.example.platform.common.event.AppointmentEvent;
import com.example.platform.common.event.AppointmentEventType;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
@Transactional
public class AppointmentService {

    private final AppointmentRepository repository;
    private final OutboxWriter           outboxWriter;
    private final Clock                  clock;

    public AppointmentService(AppointmentRepository repository,
                               OutboxWriter outboxWriter,
                               Clock clock) {
        this.repository  = repository;
        this.outboxWriter = outboxWriter;
        this.clock        = clock;
    }

    /**
     * @throws SlotUnavailableException (409) when the slot is already taken
     */
    public Appointment book(BookAppointmentCommand cmd) {
        if (repository.existsByDoctorIdAndSlotStartAndStatus(
                cmd.doctorId(), cmd.slotStart(), AppointmentStatus.BOOKED)) {
            throw new SlotUnavailableException(cmd.doctorId(), cmd.slotStart());
        }

        Appointment appointment = Appointment.book(
                cmd.patientId(), cmd.doctorId(), cmd.slotStart(), cmd.feeCents());

        try {
            appointment = repository.saveAndFlush(appointment);
        } catch (DataIntegrityViolationException ex) {
            throw new SlotUnavailableException(cmd.doctorId(), cmd.slotStart());
        }

        outboxWriter.write(buildEvent(appointment, AppointmentEventType.APPOINTMENT_SCHEDULED));
        return appointment;
    }

    /**
     * @throws AppointmentNotFoundException (404) when the appointment does not exist
     * @throws SlotUnavailableException     (409) when the appointment is already cancelled
     */
    public Appointment cancel(UUID id) {
        Appointment appointment = findOrThrow(id);

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new SlotUnavailableException("Appointment " + id + " is already cancelled");
        }

        appointment.cancel();
        outboxWriter.write(buildEvent(appointment, AppointmentEventType.APPOINTMENT_CANCELLED));
        return appointment;
    }

    @Transactional(readOnly = true)
    public Appointment get(UUID id) {
        return findOrThrow(id);
    }

    // ── private helpers ───────────────────────────────────────────────────────

    private Appointment findOrThrow(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new AppointmentNotFoundException(id));
    }

    private AppointmentEvent buildEvent(Appointment a, AppointmentEventType type) {
        return new AppointmentEvent(
                UUID.randomUUID(),
                type,
                a.getId(),
                a.getPatientId(),
                a.getDoctorId(),
                a.getSlotStart(),
                a.getFeeCents(),
                Instant.now(clock));
    }
}
