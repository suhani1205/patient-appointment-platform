package com.example.platform.notification;

import com.example.platform.common.codec.EventCodec;
import com.example.platform.common.event.AppointmentEvent;
import com.example.platform.common.event.AppointmentEventType;
import com.example.platform.common.event.Topics;
import com.example.platform.notification.domain.NotificationRepository;
import com.example.platform.notification.service.LoggingNotificationSender;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "kafka.error-handler.initial-interval-ms=100",
                "kafka.error-handler.max-elapsed-time-ms=700"
        })
@Testcontainers(disabledWithoutDocker = true)
class NotificationIT {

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

    @Autowired NotificationRepository    notificationRepo;
    @Autowired EventCodec                codec;
    @MockitoSpyBean LoggingNotificationSender sender;   // spy, not mock — real bean is wrapped

    private KafkaTemplate<String, String> producer;

    @BeforeEach
    void setUpProducer() {
        producer = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,      kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,   StringSerializer.class.getName(),
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName())));
    }

    @Test
    void sameEventTwice_producesExactlyOneNotification() throws Exception {
        AppointmentEvent event = scheduledEvent();
        String json = encode(event);

        producer.send(Topics.APPOINTMENT_EVENTS, event.patientId().toString(), json).get();
        producer.send(Topics.APPOINTMENT_EVENTS, event.patientId().toString(), json).get();

        await().atMost(10, TimeUnit.SECONDS).untilAsserted(() ->
                assertThat(notificationRepo.findByPatientIdOrderBySentAtDesc(event.patientId()))
                        .hasSize(1));
    }

    @Test
    void senderThrowsOnceThenSucceeds_retriedAndProducesOneNotification() throws Exception {
        // First call throws; subsequent calls delegate to real implementation.
        doThrow(new RuntimeException("sender down"))
                .doCallRealMethod()
                .when(sender).send(any());

        AppointmentEvent event = scheduledEvent();
        producer.send(Topics.APPOINTMENT_EVENTS, event.patientId().toString(), encode(event)).get();

        // After the retry the notification is saved exactly once.
        await().atMost(10, TimeUnit.SECONDS).untilAsserted(() ->
                assertThat(notificationRepo.findByPatientIdOrderBySentAtDesc(event.patientId()))
                        .hasSize(1));
    }

    @Test
    void malformedJson_landsOnDlt_consumerContinues() throws Exception {
        // Send a poison message
        producer.send(Topics.APPOINTMENT_EVENTS, "bad-key", "not-valid-json").get();

        // Send a valid message immediately after
        AppointmentEvent valid = scheduledEvent();
        producer.send(Topics.APPOINTMENT_EVENTS, valid.patientId().toString(), encode(valid)).get();

        // Consume the DLT message to verify it arrived
        KafkaConsumer<String, String> dltConsumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,        kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,                 "dlt-it-" + UUID.randomUUID(),
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,   StringDeserializer.class.getName(),
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,        "earliest"));
        dltConsumer.subscribe(List.of(Topics.APPOINTMENT_EVENTS + ".DLT"));

        try {
            await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
                var dltRecords = dltConsumer.poll(Duration.ofMillis(200));
                assertThat(dltRecords.count()).isGreaterThanOrEqualTo(1);
            });
        } finally {
            dltConsumer.close();
        }

        // Consumer kept working — the valid message was processed
        await().atMost(10, TimeUnit.SECONDS).untilAsserted(() ->
                assertThat(notificationRepo.findByPatientIdOrderBySentAtDesc(valid.patientId()))
                        .hasSize(1));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private AppointmentEvent scheduledEvent() {
        return new AppointmentEvent(
                UUID.randomUUID(),
                AppointmentEventType.APPOINTMENT_SCHEDULED,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.parse("2027-01-15T09:00:00Z"),
                5000L,
                Instant.now());
    }

    private String encode(AppointmentEvent e) {
        return new String(codec.encode(e), StandardCharsets.UTF_8);
    }
}
