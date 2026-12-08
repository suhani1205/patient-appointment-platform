# Patient Appointment Platform

A Maven multi-module microservices platform built with **Spring Boot 3.5** and **Java 25**. It demonstrates production-grade patterns — transactional outbox, idempotent Kafka consumers, dead-letter topics, optimistic locking, and database-per-service isolation — using three independently deployable services that communicate exclusively through Kafka events.

---

## Architecture

```mermaid
flowchart LR
    subgraph Client
        C([HTTP client])
    end

    subgraph appointment-service [:8081]
        A_API[REST API\nPOST /api/appointments\nDELETE /api/appointments/:id]
        A_DB[(appointments DB)]
        A_OUT[outbox_events]
        A_REL[OutboxRelay\n@Scheduled 500 ms]
    end

    subgraph Kafka
        T[[appointment.events\n3 partitions]]
        DLT[[appointment.events.DLT]]
    end

    subgraph notification-service [:8082]
        N_CON[KafkaListener]
        N_DB[(notifications DB)]
    end

    subgraph billing-service [:8083]
        B_CON[KafkaListener]
        B_DB[(billing DB)]
    end

    C -->|book / cancel| A_API
    A_API -->|write atomically| A_DB
    A_API -->|write atomically| A_OUT
    A_REL -->|poll FOR UPDATE SKIP LOCKED| A_OUT
    A_REL -->|produce acks=all| T
    T -->|consume| N_CON
    T -->|consume| B_CON
    N_CON -->|idempotent save| N_DB
    B_CON -->|idempotent save| B_DB
    N_CON -->|on exhausted retries| DLT
    B_CON -->|on exhausted retries| DLT
```

---

## Tech stack

| Concern | Choice |
|---|---|
| Language / runtime | Java 25, Spring Boot 3.5.3 |
| Persistence | PostgreSQL 16, Spring Data JPA, Flyway 10 |
| Messaging | Apache Kafka 3.8 (KRaft mode, no ZooKeeper) |
| Testing | JUnit 5, Mockito, Testcontainers, Awaitility |
| Build | Maven 3.9 multi-module |
| Containerisation | Docker BuildKit multi-stage, docker compose |

---

## How to run

### Prerequisites

- Docker Desktop (or equivalent) with BuildKit enabled
- Ports 5432, 29092, 8081–8083 free on your machine

### Start everything

```bash
# First run builds all three service images (~3-5 min)
docker compose up --build

# Subsequent runs reuse the layer cache — much faster
docker compose up
```

All services start only after Postgres and Kafka pass their healthchecks.

---

## curl examples

```bash
# Book an appointment
curl -i -X POST http://localhost:8081/api/appointments \
  -H 'Content-Type: application/json' \
  -d '{
    "patientId":  "11111111-0000-0000-0000-000000000001",
    "doctorId":   "22222222-0000-0000-0000-000000000001",
    "slotStart":  "2027-03-01T10:00:00Z",
    "feeCents":   7500
  }'
# → 201 Created  Location: /api/appointments/<id>

# Cancel an appointment  (replace <id> with the UUID from Location)
curl -i -X DELETE http://localhost:8081/api/appointments/<id>
# → 200 OK

# Double-book the same doctor+slot → conflict
curl -i -X POST http://localhost:8081/api/appointments \
  -H 'Content-Type: application/json' \
  -d '{
    "patientId":  "33333333-0000-0000-0000-000000000001",
    "doctorId":   "22222222-0000-0000-0000-000000000001",
    "slotStart":  "2027-03-01T10:00:00Z",
    "feeCents":   7500
  }'
# → 409 Conflict
```

After booking, the downstream services consume the event within a few seconds. Verify via the databases directly (or extend the services with query endpoints).

---

## How to run the tests

```bash
# Run all unit + integration tests across every module
# (requires Docker for the Testcontainers ITs)
mvn verify

# Run only a specific module's tests
mvn -pl appointment-service  verify
mvn -pl notification-service verify
mvn -pl billing-service      verify

# Skip ITs during rapid development
mvn verify -DskipITs
```

---

## Design decisions & trade-offs

### 1 — Transactional outbox (dual-write solution)
Writing the domain record and the outbox row in the **same local transaction** (appointment + outbox_events) eliminates the dual-write problem: either both rows land or neither does. The `OutboxRelay` polls every 500 ms with `FOR UPDATE SKIP LOCKED` and publishes to Kafka; only on a successful `send().get()` is the row marked published. This guarantees **at-least-once** delivery without a distributed transaction.

### 2 — At-least-once delivery + idempotent consumers
Kafka delivers each message at least once (producer `acks=all`, idempotent producer). Consumers deduplicate via a `processed_events` table keyed on `eventId`. Because the deduplication check and the business write are wrapped in the same `@Transactional` boundary, a retry of the same `eventId` is a no-op.

### 3 — `patientId` as the Kafka partition key
All events for a given patient land on the **same partition**, so APPOINTMENT_SCHEDULED is always visible to a consumer before APPOINTMENT_CANCELLED for the same patient, preserving causal ordering without a global lock.

### 4 — `FOR UPDATE SKIP LOCKED` on the outbox
Multiple relay instances (or a future horizontal scale-out) can poll concurrently without producing duplicate messages: each instance locks and owns a distinct batch. Rows locked by another transaction are silently skipped rather than causing contention.

### 5 — Retry with exponential back-off + Dead Letter Topic
`DefaultErrorHandler` retries transient failures (e.g. `InvoiceNotFoundException` before the BOOKED event arrives) with 500 ms initial delay × 2 multiplier, up to ~3.5 s total. After exhaustion the record is routed to `appointment.events.DLT` on the **same partition** for auditability. `InvalidEventException` (malformed payload) is non-retryable and goes straight to DLT.

### 6 — Partial unique index (`WHERE status = 'BOOKED'`)
A standard unique index on `(doctor_id, slot_start)` would permanently block re-booking after a cancellation. The partial index enforces uniqueness only across `BOOKED` rows, so a cancelled slot is freely reclaimable. The application-level check + `DataIntegrityViolationException` catch handles the race between the query and the insert.

### 7 — Database per service
Each service owns its own PostgreSQL database (`appointments`, `notifications`, `billing`). Schema changes in one service never require coordination with others, Flyway migrations run independently, and the services can be extracted to separate database hosts in production without code changes.
