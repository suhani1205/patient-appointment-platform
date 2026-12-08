package com.example.platform.common.codec;

import com.example.platform.common.event.AppointmentEvent;
import com.example.platform.common.event.AppointmentEventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventCodecTest {

    private EventCodec codec;

    @BeforeEach
    void setUp() { codec = new EventCodec(); }

    // ── happy path ────────────────────────────────────────────────────────────

    @Test
    void encode_producesNonEmptyBytes() {
        assertThat(codec.encode(sampleEvent())).isNotEmpty();
    }

    @Test
    void decode_roundtrip_returnsEqualEvent() {
        AppointmentEvent original = sampleEvent();
        assertThat(codec.decode(codec.encode(original))).isEqualTo(original);
    }

    @Test
    void encode_then_decode_preservesAllFields() {
        AppointmentEvent original = sampleEvent();
        AppointmentEvent decoded  = codec.decode(codec.encode(original));

        assertThat(decoded.eventId()).isEqualTo(original.eventId());
        assertThat(decoded.eventType()).isEqualTo(AppointmentEventType.APPOINTMENT_SCHEDULED);
        assertThat(decoded.appointmentId()).isEqualTo(original.appointmentId());
        assertThat(decoded.patientId()).isEqualTo(original.patientId());
        assertThat(decoded.doctorId()).isEqualTo(original.doctorId());
        assertThat(decoded.slotStart()).isEqualTo(original.slotStart());
        assertThat(decoded.feeCents()).isEqualTo(original.feeCents());
        assertThat(decoded.occurredAt()).isEqualTo(original.occurredAt());
    }

    // ── invalid payloads ──────────────────────────────────────────────────────

    @Test
    void decode_nullBytes_throwsInvalidEventException() {
        assertThatThrownBy(() -> codec.decode(null))
                .isInstanceOf(InvalidEventException.class)
                .hasMessageContaining("null or empty");
    }

    @Test
    void decode_emptyBytes_throwsInvalidEventException() {
        assertThatThrownBy(() -> codec.decode(new byte[0]))
                .isInstanceOf(InvalidEventException.class)
                .hasMessageContaining("null or empty");
    }

    @Test
    void decode_garbageBytes_throwsInvalidEventException() {
        assertThatThrownBy(() -> codec.decode("not-json".getBytes()))
                .isInstanceOf(InvalidEventException.class)
                .hasMessageContaining("Failed to decode");
    }

    @Test
    void decode_missingRequiredFields_throwsInvalidEventException() {
        // A bare '{}' deserialises to a record with all-null fields → validation rejects it.
        assertThatThrownBy(() -> codec.decode("{}".getBytes()))
                .isInstanceOf(InvalidEventException.class)
                .hasMessageContaining("missing one or more required fields");
    }

    @Test
    void decode_missingEventType_throwsInvalidEventException() {
        String json = """
                {"eventId":"00000000-0000-0000-0000-000000000001",
                 "appointmentId":"00000000-0000-0000-0000-000000000002",
                 "patientId":"00000000-0000-0000-0000-000000000003",
                 "doctorId":"00000000-0000-0000-0000-000000000004",
                 "slotStart":"2026-03-15T09:00:00Z",
                 "feeCents":15000,
                 "occurredAt":"2026-03-01T12:00:00Z"}
                """;
        // eventType is absent → null after deserialization → validation throws
        assertThatThrownBy(() -> codec.decode(json.getBytes()))
                .isInstanceOf(InvalidEventException.class)
                .hasMessageContaining("missing one or more required fields");
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private static AppointmentEvent sampleEvent() {
        return new AppointmentEvent(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                AppointmentEventType.APPOINTMENT_SCHEDULED,
                UUID.fromString("00000000-0000-0000-0000-000000000002"),
                UUID.fromString("00000000-0000-0000-0000-000000000003"),
                UUID.fromString("00000000-0000-0000-0000-000000000004"),
                Instant.parse("2026-03-15T09:00:00Z"),
                15000L,
                Instant.parse("2026-03-01T12:00:00Z")
        );
    }
}
