package com.example.platform.appointment.outbox;

import com.example.platform.common.event.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.ExecutionException;

/**
 * Polls the outbox table every 500 ms and forwards unpublished events to Kafka.
 *
 * <h3>Delivery guarantee: at-least-once</h3>
 * The relay sends to Kafka and <em>then</em> marks the row published — both in
 * separate steps. If the JVM crashes after the Kafka send but before the DB
 * commit, the row is still unpublished and will be re-sent on the next poll.
 * Consumers must therefore be idempotent (or use Kafka's exactly-once semantics).
 *
 * <h3>Why SKIP LOCKED</h3>
 * {@code FOR UPDATE SKIP LOCKED} means: "lock the rows I read; if a row is
 * already locked by another transaction, skip it rather than block."
 * In a single-instance deployment this prevents a slow relay invocation (fixedDelay
 * means the next tick starts 500 ms after the previous one <em>finishes</em>) from
 * ever competing with itself. In a multi-instance deployment it lets N replicas
 * each pick a non-overlapping batch without coordination overhead.
 *
 * <h3>Why stop the batch on failure</h3>
 * Events for the same patient are keyed to the same Kafka partition, so consumers
 * see them in creation order. If event #3 fails but we send #4, the consumer
 * processes #4 before #3. When the relay retries #3, the consumer sees it out of
 * order. Stopping the batch preserves the outbox ordering guarantee: a later event
 * is never delivered before an earlier one for the same key.
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int BATCH_SIZE = 100;

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxRelay(OutboxEventRepository repository,
                       KafkaTemplate<String, String> kafkaTemplate) {
        this.repository    = repository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelay = 500)
    @Transactional
    public void relay() {
        List<OutboxEvent> batch = repository.findUnpublishedForUpdate(BATCH_SIZE);
        if (batch.isEmpty()) {
            return;
        }

        for (OutboxEvent event : batch) {
            try {
                kafkaTemplate
                        .send(Topics.APPOINTMENT_EVENTS, event.getPartitionKey(), event.getPayload())
                        .get();                     // block until broker ack (acks=all)

                event.markPublished();              // dirty-checked → flushed at commit

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // restore interrupt flag
                log.warn("Outbox relay interrupted at event {}", event.getId());
                break;                              // stop batch, retry next tick

            } catch (ExecutionException e) {
                log.error("Kafka send failed for event {} (attempt {}): {}",
                        event.getId(), event.getAttempts() + 1, e.getCause().getMessage());
                event.incrementAttempts();          // dirty-checked → flushed at commit
                break;                              // stop batch to preserve per-key ordering
            }
        }
        // Transaction commits here: published_at / attempts updates are flushed atomically.
    }
}
