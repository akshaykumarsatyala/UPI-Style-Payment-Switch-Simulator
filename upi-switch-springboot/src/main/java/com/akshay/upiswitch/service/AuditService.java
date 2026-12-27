package com.akshay.upiswitch.service;

import com.akshay.upiswitch.config.KafkaTopicsConfig;
import com.akshay.upiswitch.dto.SwitchEvent;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final KafkaProducerService producer;

    public AuditService(KafkaProducerService producer) {
        this.producer = producer;
    }

    /** Every audit record is emitted to Kafka and projected into PostgreSQL by EventProjectionListener. */
    public void emit(String utr, String eventType, String source, String status, String detail) {
        SwitchEvent event = SwitchEvent.of(eventType, utr, source, status);
        event.setReason(detail);
        producer.send(KafkaTopicsConfig.PAYMENT_EVENTS, utr, event);
    }
}
