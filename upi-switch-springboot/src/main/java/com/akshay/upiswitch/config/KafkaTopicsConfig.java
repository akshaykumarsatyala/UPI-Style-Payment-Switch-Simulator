package com.akshay.upiswitch.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicsConfig {
    public static final String PAYMENT_REQUESTS = "upi.payment.requests";
    public static final String BANK_RESPONSES = "upi.bank.responses";
    public static final String PAYMENT_RETRIES = "upi.payment.retries";
    public static final String REVERSAL_REQUESTS = "upi.reversal.requests";
    public static final String PAYMENT_EVENTS = "upi.payment.events";
    public static final String RECONCILIATION_EVENTS = "upi.reconciliation.events";

    @Bean
    public NewTopic paymentRequests() {
        return TopicBuilder.name(PAYMENT_REQUESTS).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic bankResponses() {
        return TopicBuilder.name(BANK_RESPONSES).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic paymentRetries() {
        return TopicBuilder.name(PAYMENT_RETRIES).partitions(2).replicas(1).build();
    }

    @Bean
    public NewTopic reversalRequests() {
        return TopicBuilder.name(REVERSAL_REQUESTS).partitions(2).replicas(1).build();
    }

    @Bean
    public NewTopic paymentEvents() {
        return TopicBuilder.name(PAYMENT_EVENTS).partitions(2).replicas(1).build();
    }

    @Bean
    public NewTopic reconciliationEvents() {
        return TopicBuilder.name(RECONCILIATION_EVENTS).partitions(1).replicas(1).build();
    }
}
