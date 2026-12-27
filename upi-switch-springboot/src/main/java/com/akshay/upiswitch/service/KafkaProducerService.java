package com.akshay.upiswitch.service;

import com.akshay.upiswitch.dto.SwitchEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class KafkaProducerService {
    private static final Logger log = LoggerFactory.getLogger(KafkaProducerService.class);
    private final KafkaTemplate<String, SwitchEvent> kafkaTemplate;

    public KafkaProducerService(KafkaTemplate<String, SwitchEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void send(String topic, String key, SwitchEvent event) {
        log.info("Kafka -> {} [{}] {} {}", topic, key, event.getEventType(), event.getStatus());
        String recordKey = key == null ? event.getUtr() : key;
        kafkaTemplate.send(topic, recordKey, event).whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Kafka publish failed for topic={} key={} event={}", topic, recordKey, event.getEventType(), ex);
            }
        });
    }
}
