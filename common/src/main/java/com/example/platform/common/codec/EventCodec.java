package com.example.platform.common.codec;

import com.example.platform.common.event.AppointmentEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;

/**
 * Encodes and decodes {@link AppointmentEvent} to/from JSON bytes using Jackson.
 *
 * <p>Throws {@link InvalidEventException} (unchecked) on any serialisation or
 * deserialisation failure so callers never need to handle checked {@link IOException}.
 */
public class EventCodec {

    private final ObjectMapper mapper;

    public EventCodec() {
        this.mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    /** For testing or custom configuration. */
    EventCodec(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * Serialises {@code event} to UTF-8 JSON bytes.
     *
     * @throws InvalidEventException if serialisation fails
     */
    public byte[] encode(AppointmentEvent event) {
        try {
            return mapper.writeValueAsBytes(event);
        } catch (JsonProcessingException e) {
            throw new InvalidEventException("Failed to encode AppointmentEvent", e);
        }
    }

    /**
     * Deserialises {@code bytes} back to an {@link AppointmentEvent}.
     *
     * @throws InvalidEventException if the payload is null, empty, malformed, or missing
     *                               required fields (eventId, eventType, appointmentId,
     *                               patientId, doctorId, slotStart, occurredAt)
     */
    public AppointmentEvent decode(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new InvalidEventException(
                    "Cannot decode null or empty payload",
                    new IllegalArgumentException("bytes is null or empty"));
        }
        AppointmentEvent event;
        try {
            event = mapper.readValue(bytes, AppointmentEvent.class);
        } catch (IOException e) {
            throw new InvalidEventException("Failed to decode AppointmentEvent", e);
        }
        validate(event);
        return event;
    }

    // ── private helpers ───────────────────────────────────────────────────────

    private void validate(AppointmentEvent e) {
        if (e.eventId()       == null
         || e.eventType()     == null
         || e.appointmentId() == null
         || e.patientId()     == null
         || e.doctorId()      == null
         || e.slotStart()     == null
         || e.occurredAt()    == null) {
            throw new InvalidEventException(
                    "AppointmentEvent is missing one or more required fields",
                    new IllegalArgumentException("null required field in " + e));
        }
    }
}
