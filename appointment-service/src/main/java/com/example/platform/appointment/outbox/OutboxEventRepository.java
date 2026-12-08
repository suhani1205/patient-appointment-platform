package com.example.platform.appointment.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Fetches at most {@code limit} unpublished events, oldest-first, with a
     * row-level write lock. {@code SKIP LOCKED} skips any rows already locked by
     * a concurrent transaction so multiple relay instances never block each other.
     */
    @Query(value = """
            SELECT *
              FROM outbox_events
             WHERE published_at IS NULL
             ORDER BY created_at
             LIMIT :limit
               FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> findUnpublishedForUpdate(@Param("limit") int limit);
}
