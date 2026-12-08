package com.example.platform.appointment.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {

    /**
     * Used by the service to give a clear 409 before attempting the INSERT.
     * The partial unique index on (doctor_id, slot_start) WHERE status = 'BOOKED'
     * acts as the final safety net for concurrent requests that pass this check.
     */
    boolean existsByDoctorIdAndSlotStartAndStatus(
            UUID doctorId, Instant slotStart, AppointmentStatus status);
}
