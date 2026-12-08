package com.example.platform.appointment.config;

import com.example.platform.common.codec.EventCodec;
import com.example.platform.common.event.Topics;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;

import java.util.HashMap;
import java.util.Map;

@Configuration
public class KafkaConfig {

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    // ── Producer ─────────────────────────────────────────────────────────────

    @Bean
    public ProducerFactory<String, String> producerFactory() {
        Map<String, Object> props = new HashMap<>();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,  bootstrapServers);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,   StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        // acks=all: leader waits for all in-sync replicas to write before acking.
        // Combined with idempotence this gives exactly-once per producer session.
        props.put(ProducerConfig.ACKS_CONFIG,                "all");
        // Idempotence: Kafka deduplicates retried sends within the same producer epoch.
        // Requires acks=all and retries > 0 (Kafka sets retries=MAX_INT automatically).
        props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG,  true);
        return new DefaultKafkaProducerFactory<>(props);
    }

    @Bean
    public KafkaTemplate<String, String> kafkaTemplate(ProducerFactory<String, String> pf) {
        return new KafkaTemplate<>(pf);
    }

    // ── Topics ────────────────────────────────────────────────────────────────

    /**
     * Spring Kafka's KafkaAdmin creates topics declared as {@link NewTopics} beans
     * on application startup if they do not already exist.
     * 3 partitions → up to 3 relay/consumer instances can run in parallel.
     * 1 replica is fine for local dev; use 3 in production.
     */
    @Bean
    public NewTopics appointmentTopics() {
        return new NewTopics(
                TopicBuilder.name(Topics.APPOINTMENT_EVENTS)
                        .partitions(3)
                        .replicas(1)
                        .build()
        );
    }

    // ── Shared codec ─────────────────────────────────────────────────────────

    @Bean
    public EventCodec eventCodec() {
        return new EventCodec();
    }

    @Bean
    public java.time.Clock clock() {
        return java.time.Clock.systemUTC();
    }
}
