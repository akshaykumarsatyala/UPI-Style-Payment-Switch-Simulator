package com.akshay.upiswitch.listener;

import com.akshay.upiswitch.config.KafkaTopicsConfig;
import com.akshay.upiswitch.dto.SwitchEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/** Consumes the retry command topic; RetryScheduler performs the actual due-time dispatch. */
@Component
public class RetryQueueListener {
    private static final Logger log = LoggerFactory.getLogger(RetryQueueListener.class);

    @KafkaListener(topics = KafkaTopicsConfig.PAYMENT_RETRIES,
            groupId = "upi-switch-retry-queue")
    public void onRetryQueued(SwitchEvent event, Acknowledgment ack) {
        log.info("Retry command accepted for {} ({})", event.getUtr(), event.getReason());
        ack.acknowledge();
    }
}
