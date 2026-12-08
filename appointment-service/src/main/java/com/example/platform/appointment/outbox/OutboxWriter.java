package com.example.platform.appointment.outbox;

import com.example.platform.common.codec.EventCodec;
import com.example.platform.common.event.AppointmentEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

/**
 * Writes a single {@link OutboxEvent} row in the <em>caller's</em> transaction.
 *
 * <p>{@code Propagation.MANDATORY} enforces the contract: if no active transaction
 * exists when this method is called, Spring throws
 * {@link org.springframework.transaction.IllegalTransactionStateException} immediately.
 * This makes it impossible to accidentally call OutboxWriter outside of a business
 * transaction and silently skip the event.
 */
@Component
public class OutboxWriter {

    private final OutboxEventRepository repository;
    private final EventCodec codec;

    public OutboxWriter(OutboxEventRepository repository, EventCodec codec) {
        this.repository = repository;
        this.codec = codec;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void write(AppointmentEvent event) {
        String payload = new String(codec.encode(event), StandardCharsets.UTF_8);

        OutboxEvent row = OutboxEvent.of(
                event.eventId(),
                event.appointmentId(),
                event.eventType().name(),
                event.patientId().toString(),   // Kafka partition key
                payload
        );

        repository.save(row);
    }
}
