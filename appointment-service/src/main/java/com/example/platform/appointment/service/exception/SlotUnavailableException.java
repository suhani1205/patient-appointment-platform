package com.example.platform.appointment.service.exception;

import java.time.Instant;
import java.util.UUID;

public class SlotUnavailableException extends RuntimeException {

    public SlotUnavailableException(UUID doctorId, Instant slotStart) {
        super("Doctor " + doctorId + " already has a BOOKED appointment at " + slotStart);
    }

    public SlotUnavailableException(String message) {
        super(message);
    }
}
