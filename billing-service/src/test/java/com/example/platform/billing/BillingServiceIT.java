package com.example.platform.billing;

import com.example.platform.billing.domain.InvoiceRepository;
import com.example.platform.billing.domain.InvoiceStatus;
import com.example.platform.common.codec.EventCodec;
import com.example.platform.common.event.AppointmentEvent;
import com.example.platform.common.event.AppointmentEventType;
import com.example.platform.common.event.Topics;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "kafka.error-handler.initial-interval-ms=100",
                "kafka.error-handler.max-elapsed-time-ms=700"
        })
@Testcontainers(disabledWithoutDocker = true)
class BillingServiceIT {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static KafkaContainer kafka =
            new KafkaContainer(DockerImageName.parse("apache/kafka:3.8.0"));

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",         postgres::getJdbcUrl);
        r.add("spring.datasource.username",     postgres::getUsername);
        r.add("spring.datasource.password",     postgres::getPassword);
        r.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired InvoiceRepository invoiceRepo;
    @Autowired EventCodec        codec;

    private KafkaTemplate<String, String> producer;

    @BeforeEach
    void setUpProducer() {
        producer = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,      kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,   StringSerializer.class.getName(),
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName())));
    }

    @Test
    void bookedThenCancelled_invoiceIsVoided() throws Exception {
        UUID apptId    = UUID.randomUUID();
        UUID patientId = UUID.randomUUID();
        UUID doctorId  = UUID.randomUUID();

        send(bookedEvent(apptId, patientId, doctorId));

        await().atMost(10, TimeUnit.SECONDS).untilAsserted(() ->
                assertThat(invoiceRepo.findByAppointmentId(apptId))
                        .isPresent()
                        .hasValueSatisfying(inv -> assertThat(inv.getStatus()).isEqualTo(InvoiceStatus.PENDING)));

        send(cancelledEvent(apptId, patientId, doctorId));

        await().atMost(10, TimeUnit.SECONDS).untilAsserted(() ->
                assertThat(invoiceRepo.findByAppointmentId(apptId))
                        .hasValueSatisfying(inv -> assertThat(inv.getStatus()).isEqualTo(InvoiceStatus.VOID)));
    }

    @Test
    void duplicateBooked_producesOnlyOneInvoice() throws Exception {
        UUID apptId    = UUID.randomUUID();
        UUID patientId = UUID.randomUUID();
        UUID doctorId  = UUID.randomUUID();

        // Same event redelivered twice (same eventId → same eventId)
        AppointmentEvent event = bookedEvent(apptId, patientId, doctorId);
        send(event);
        send(event);

        await().atMost(10, TimeUnit.SECONDS).until(() ->
                invoiceRepo.findByAppointmentId(apptId).isPresent());

        // Give the second delivery time to be processed
        Thread.sleep(500);
        assertThat(invoiceRepo.findAll().stream()
                .filter(inv -> inv.getAppointmentId().equals(apptId))
                .count()).isEqualTo(1);
    }

    @Test
    void cancelledWithNoInvoice_landsOnDlt() throws Exception {
        UUID apptId    = UUID.randomUUID();
        UUID patientId = UUID.randomUUID();
        UUID doctorId  = UUID.randomUUID();

        send(cancelledEvent(apptId, patientId, doctorId));

        // After exhausting retries the message lands in appointment-events.DLT
        KafkaConsumer<String, String> dltConsumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,        kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,                 "dlt-billing-" + UUID.randomUUID(),
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,   StringDeserializer.class.getName(),
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,        "earliest"));
        dltConsumer.subscribe(List.of(Topics.APPOINTMENT_EVENTS + ".DLT"));

        try {
            await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
                var records = dltConsumer.poll(Duration.ofMillis(200));
                assertThat(records.count()).isGreaterThanOrEqualTo(1);
            });
        } finally {
            dltConsumer.close();
        }

        // No invoice was created
        assertThat(invoiceRepo.findByAppointmentId(apptId)).isEmpty();
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private AppointmentEvent bookedEvent(UUID apptId, UUID patientId, UUID doctorId) {
        return new AppointmentEvent(UUID.randomUUID(), AppointmentEventType.APPOINTMENT_SCHEDULED,
                apptId, patientId, doctorId, Instant.parse("2027-01-15T09:00:00Z"), 5000L, Instant.now());
    }

    private AppointmentEvent cancelledEvent(UUID apptId, UUID patientId, UUID doctorId) {
        return new AppointmentEvent(UUID.randomUUID(), AppointmentEventType.APPOINTMENT_CANCELLED,
                apptId, patientId, doctorId, Instant.parse("2027-01-15T09:00:00Z"), 5000L, Instant.now());
    }

    private void send(AppointmentEvent e) throws Exception {
        String json = new String(codec.encode(e), StandardCharsets.UTF_8);
        producer.send(Topics.APPOINTMENT_EVENTS, e.patientId().toString(), json).get();
    }
}
