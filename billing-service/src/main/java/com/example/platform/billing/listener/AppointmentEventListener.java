package com.example.platform.billing.listener;

import com.example.platform.billing.service.BillingService;
import com.example.platform.common.codec.EventCodec;
import com.example.platform.common.event.AppointmentEvent;
import com.example.platform.common.event.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class AppointmentEventListener {

    private final EventCodec     codec;
    private final BillingService billingService;

    public AppointmentEventListener(EventCodec codec, BillingService billingService) {
        this.codec          = codec;
        this.billingService = billingService;
    }

    @KafkaListener(topics = Topics.APPOINTMENT_EVENTS, groupId = "billing-service")
    public void onMessage(String payload) {
        AppointmentEvent event = codec.decode(payload.getBytes(StandardCharsets.UTF_8));
        billingService.handle(event);
    }
}
