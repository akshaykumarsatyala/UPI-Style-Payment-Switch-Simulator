package com.akshay.upiswitch.listener;

import com.akshay.upiswitch.config.KafkaTopicsConfig;
import com.akshay.upiswitch.domain.entity.TransactionEvent;
import com.akshay.upiswitch.domain.repository.TransactionEventRepository;
import com.akshay.upiswitch.dto.SwitchEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
public class EventProjectionListener {
    private final TransactionEventRepository events;

    public EventProjectionListener(TransactionEventRepository events) {
        this.events = events;
    }

    @KafkaListener(topics = KafkaTopicsConfig.PAYMENT_EVENTS, groupId = "upi-switch-audit-projection")
    public void onEvent(SwitchEvent event, Acknowledgment ack) {
        TransactionEvent row = new TransactionEvent();
        row.setUtr(event.getUtr());
        row.setEventType(event.getEventType());
        row.setSource(event.getSource());
        row.setStatus(event.getStatus());
        row.setDetail(event.getReason());
        row.setCreatedAt(event.getTimestamp() != null ? event.getTimestamp() : java.time.LocalDateTime.now());
        events.save(row);
        ack.acknowledge();
    }
}
