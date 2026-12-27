package com.akshay.upiswitch.listener;

import com.akshay.upiswitch.config.KafkaTopicsConfig;
import com.akshay.upiswitch.dto.SwitchEvent;
import com.akshay.upiswitch.service.KafkaProducerService;
import com.akshay.upiswitch.service.SimulationConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/** Simulates the remitting/beneficiary bank host called by the UPI switch. */
@Component
public class BankSimulatorListener {
    private static final Logger log = LoggerFactory.getLogger(BankSimulatorListener.class);

    private final SimulationConfig config;
    private final KafkaProducerService producer;

    public BankSimulatorListener(SimulationConfig config, KafkaProducerService producer) {
        this.config = config;
        this.producer = producer;
    }

    @KafkaListener(topics = KafkaTopicsConfig.PAYMENT_REQUESTS,
            groupId = "upi-switch-bank-simulator", concurrency = "3")
    public void authorize(SwitchEvent request, Acknowledgment ack) {
        int attempt = request.getRetryCount() == null ? 0 : request.getRetryCount();
        int latency = config.getLatencyMs();
        if (latency > 0) {
            try { Thread.sleep(latency); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        String outcome = config.decideBankOutcome(request.getUtr(), attempt);

        SwitchEvent response = SwitchEvent.of("BANK_RESPONSE", request.getUtr(),
                "BANK:" + request.getPayeeBankCode(), outcome);
        response.setAmount(request.getAmount());
        response.setPayerVpa(request.getPayerVpa());
        response.setPayeeVpa(request.getPayeeVpa());
        response.setPayerBankCode(request.getPayerBankCode());
        response.setPayeeBankCode(request.getPayeeBankCode());
        response.setClientTxnId(request.getClientTxnId());
        response.setRetryCount(attempt);
        response.setReason("Bank authorization attempt " + (attempt + 1) + " => " + outcome);

        log.info("Bank simulator {} attempt {} -> {}", request.getUtr(), attempt, outcome);
        producer.send(KafkaTopicsConfig.BANK_RESPONSES, request.getUtr(), response);
        ack.acknowledge();
    }
}
