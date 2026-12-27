package com.akshay.upiswitch.scheduler;

import com.akshay.upiswitch.config.KafkaTopicsConfig;
import com.akshay.upiswitch.domain.PaymentStatus;
import com.akshay.upiswitch.domain.entity.PaymentTransaction;
import com.akshay.upiswitch.domain.entity.RetryAttempt;
import com.akshay.upiswitch.domain.repository.PaymentTransactionRepository;
import com.akshay.upiswitch.domain.repository.RetryAttemptRepository;
import com.akshay.upiswitch.dto.SwitchEvent;
import com.akshay.upiswitch.service.AuditService;
import com.akshay.upiswitch.service.KafkaProducerService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** Dispatches due retries onto Kafka with exponential backoff. */
@Component
public class RetryScheduler {
    private final PaymentTransactionRepository txns;
    private final RetryAttemptRepository retries;
    private final KafkaProducerService producer;
    private final AuditService audit;

    public RetryScheduler(PaymentTransactionRepository txns,
                          RetryAttemptRepository retries,
                          KafkaProducerService producer,
                          AuditService audit) {
        this.txns = txns;
        this.retries = retries;
        this.producer = producer;
        this.audit = audit;
    }

    @Transactional
    @Scheduled(fixedDelay = 2000)
    public void dispatchDueRetries() {
        List<PaymentTransaction> due = txns.findDueRetries(LocalDateTime.now());
        for (PaymentTransaction txn : due) {
            // Push nextRetryAt forward before publish so concurrent scheduler ticks cannot double-dispatch.
            txn.setNextRetryAt(LocalDateTime.now().plusMinutes(10));
            txn.setUpdatedAt(LocalDateTime.now());
            txns.save(txn);

            SwitchEvent event = SwitchEvent.of("PAYMENT_RETRY", txn.getUtr(), "SWITCH:RETRY_SCHEDULER", "RETRY_PENDING");
            event.setAmount(txn.getAmount());
            event.setPayerVpa(txn.getPayerVpa());
            event.setPayeeVpa(txn.getPayeeVpa());
            event.setPayerBankCode(txn.getPayerBankCode());
            event.setPayeeBankCode(txn.getPayeeBankCode());
            event.setClientTxnId(txn.getClientTxnId());
            event.setRetryCount(txn.getRetryCount());
            event.setReason("Exponential-backoff retry " + txn.getRetryCount() + "/" + txn.getMaxRetries());
            producer.send(KafkaTopicsConfig.PAYMENT_REQUESTS, txn.getUtr(), event);

            RetryAttempt attempt = retries.findByUtrOrderByAttemptNoAsc(txn.getUtr()).stream()
                    .filter(a -> a.getAttemptNo().equals(txn.getRetryCount()) && a.getExecutedAt() == null)
                    .findFirst().orElse(null);
            if (attempt != null) {
                attempt.setExecutedAt(LocalDateTime.now());
                attempt.setOutcome("DISPATCHED");
                retries.save(attempt);
            }
            audit.emit(txn.getUtr(), "RETRY_DISPATCHED", "KAFKA:upi.payment.requests", "RETRY_PENDING",
                    "Retry attempt " + txn.getRetryCount() + " republished to bank simulator");
        }
    }
}
