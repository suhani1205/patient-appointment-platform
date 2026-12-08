package com.example.platform.appointment;

import com.example.platform.appointment.outbox.OutboxEventRepository;
import com.example.platform.common.codec.EventCodec;
import com.example.platform.common.event.AppointmentEventType;
import com.example.platform.common.event.Topics;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.concurrent.TimeUnit;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class AppointmentServiceIT {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static KafkaContainer kafka =
            new KafkaContainer(DockerImageName.parse("apache/kafka:3.8.0"));

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",           postgres::getJdbcUrl);
        r.add("spring.datasource.username",       postgres::getUsername);
        r.add("spring.datasource.password",       postgres::getPassword);
        r.add("spring.kafka.bootstrap-servers",   kafka::getBootstrapServers);
    }

    @Autowired MockMvc                mockMvc;
    @Autowired OutboxEventRepository  outboxRepo;
    @Autowired EventCodec             codec;

    private KafkaConsumer<String, String> consumer;

    private static final UUID PATIENT_ID = UUID.fromString("11111111-0000-0000-0000-000000000001");
    private static final UUID DOCTOR_ID  = UUID.fromString("22222222-0000-0000-0000-000000000001");

    @BeforeEach
    void setUpConsumer() {
        consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,  kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,           "it-" + UUID.randomUUID(),
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,   StringDeserializer.class.getName(),
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,  "earliest"));
        consumer.subscribe(List.of(Topics.APPOINTMENT_EVENTS));
    }

    @AfterEach
    void tearDownConsumer() { consumer.close(); }

    @Test
    void bookAndCancel_producesEventsWithSameKeyAndPartition_andOutboxFullyPublished()
            throws Exception {
        // ── book ──────────────────────────────────────────────────────────────
        String bookBody = bookJson(PATIENT_ID, DOCTOR_ID, "2027-03-01T10:00:00Z", 7500);
        String location = mockMvc.perform(post("/appointments")
                        .contentType(MediaType.APPLICATION_JSON).content(bookBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");

        String appointmentId = location.substring(location.lastIndexOf('/') + 1);

        // ── cancel ────────────────────────────────────────────────────────────
        mockMvc.perform(delete("/appointments/{id}", appointmentId))
                .andExpect(status().isOk());

        // ── wait for relay to publish both events ────────────────────────────
        List<ConsumerRecord<String, String>> records = new ArrayList<>();
        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
            consumer.poll(Duration.ofMillis(200)).forEach(records::add);
            assertThat(records).hasSizeGreaterThanOrEqualTo(2);
        });

        var booked    = records.stream().filter(r -> payload(r).eventType() == AppointmentEventType.APPOINTMENT_SCHEDULED).findFirst().orElseThrow();
        var cancelled = records.stream().filter(r -> payload(r).eventType() == AppointmentEventType.APPOINTMENT_CANCELLED).findFirst().orElseThrow();

        assertThat(booked.key()).isEqualTo(PATIENT_ID.toString());
        assertThat(cancelled.key()).isEqualTo(PATIENT_ID.toString());
        assertThat(booked.partition()).isEqualTo(cancelled.partition());

        // ── outbox fully published ────────────────────────────────────────────
        await().atMost(5, TimeUnit.SECONDS).untilAsserted(() ->
                assertThat(outboxRepo.findAll())
                        .allMatch(e -> e.getPublishedAt() != null));
    }

    @Test
    void doubleBooking_returns409() throws Exception {
        UUID p = UUID.randomUUID();
        UUID d = UUID.randomUUID();
        String slot = "2027-04-01T10:00:00Z";

        mockMvc.perform(post("/appointments")
                        .contentType(MediaType.APPLICATION_JSON).content(bookJson(p, d, slot, 5000)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/appointments")
                        .contentType(MediaType.APPLICATION_JSON).content(bookJson(p, d, slot, 5000)))
                .andExpect(status().isConflict());
    }

    @Test
    void rebookAfterCancel_returns201() throws Exception {
        UUID p = UUID.randomUUID();
        UUID d = UUID.randomUUID();
        String slot = "2027-05-01T10:00:00Z";

        String location = mockMvc.perform(post("/appointments")
                        .contentType(MediaType.APPLICATION_JSON).content(bookJson(p, d, slot, 5000)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");

        String id = location.substring(location.lastIndexOf('/') + 1);

        mockMvc.perform(delete("/appointments/{id}", id))
                .andExpect(status().isOk());

        mockMvc.perform(post("/appointments")
                        .contentType(MediaType.APPLICATION_JSON).content(bookJson(p, d, slot, 5000)))
                .andExpect(status().isCreated());
    }

    @Test
    void invalidRequest_returns400() throws Exception {
        mockMvc.perform(post("/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"patientId":null,"doctorId":null,"slotStart":null,"feeCents":-1}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownId_returns404() throws Exception {
        mockMvc.perform(get("/appointments/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private static String bookJson(UUID patient, UUID doctor, String slot, long fee) {
        return """
                {"patientId":"%s","doctorId":"%s","slotStart":"%s","feeCents":%d}
                """.formatted(patient, doctor, slot, fee);
    }

    private com.example.platform.common.event.AppointmentEvent payload(ConsumerRecord<String, String> r) {
        return codec.decode(r.value().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
