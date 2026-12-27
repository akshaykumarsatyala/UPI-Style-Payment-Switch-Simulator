package com.akshay.upiswitch.listener;

import com.akshay.upiswitch.config.KafkaTopicsConfig;
import com.akshay.upiswitch.domain.PaymentStatus;
import com.akshay.upiswitch.domain.entity.PaymentTransaction;
import com.akshay.upiswitch.domain.entity.RetryAttempt;
import com.akshay.upiswitch.domain.entity.UpiAccount;
import com.akshay.upiswitch.domain.repository.PaymentTransactionRepository;
import com.akshay.upiswitch.domain.repository.RetryAttemptRepository;
import com.akshay.upiswitch.domain.repository.UpiAccountRepository;
import com.akshay.upiswitch.dto.SwitchEvent;
import com.akshay.upiswitch.service.AuditService;
import com.akshay.upiswitch.service.LedgerService;
import com.akshay.upiswitch.service.VpaResolver;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Applies bank responses to PostgreSQL: balances, double-entry ledger, retries, status. */
@Component
public class PaymentStatusListener {
    private final PaymentTransactionRepository txns;
    private final UpiAccountRepository accounts;
    private final RetryAttemptRepository retries;
    private final VpaResolver resolver;
    private final LedgerService ledgerService;
    private final AuditService audit;

    public PaymentStatusListener(PaymentTransactionRepository txns,
                                 UpiAccountRepository accounts,
                                 RetryAttemptRepository retries,
                                 VpaResolver resolver,
                                 LedgerService ledgerService,
                                 AuditService audit) {
        this.txns = txns;
        this.accounts = accounts;
        this.retries = retries;
        this.resolver = resolver;
        this.ledgerService = ledgerService;
        this.audit = audit;
    }

    @Transactional
    @KafkaListener(topics = KafkaTopicsConfig.BANK_RESPONSES,
            groupId = "upi-switch-status-projection", concurrency = "3")
    public void onBankResponse(SwitchEvent response, Acknowledgment ack) {
        PaymentTransaction txn = txns.findByUtr(response.getUtr()).orElse(null);
        if (txn == null) {
            ack.acknowledge();
            return;
        }
        // Idempotent status handler: never settle or retry a terminal transaction twice.
        if (txn.getStatus() == PaymentStatus.SETTLED
                || txn.getStatus() == PaymentStatus.REVERSED
                || txn.getStatus() == PaymentStatus.FAILED) {
            ack.acknowledge();
            return;
        }

        String outcome = response.getStatus();
        if ("BANK_APPROVED".equals(outcome)) {
            Long payerAccountId = resolver.handle(txn.getPayerVpa()).getAccountId();
            Long payeeAccountId = resolver.handle(txn.getPayeeVpa()).getAccountId();
            UpiAccount payer;
            UpiAccount payee;
            if (payerAccountId.equals(payeeAccountId)) {
                payer = accounts.findByIdForUpdate(payerAccountId).orElseThrow();
                payee = payer;
            } else if (payerAccountId < payeeAccountId) {
                payer = accounts.findByIdForUpdate(payerAccountId).orElseThrow();
                payee = accounts.findByIdForUpdate(payeeAccountId).orElseThrow();
            } else {
                payee = accounts.findByIdForUpdate(payeeAccountId).orElseThrow();
                payer = accounts.findByIdForUpdate(payerAccountId).orElseThrow();
            }
            if (payer.getBalance().compareTo(txn.getAmount()) < 0) {
                markFailed(txn, "INSUFFICIENT_FUNDS", response.getSource());
                ack.acknowledge();
                return;
            }
            payer.setBalance(payer.getBalance().subtract(txn.getAmount()));
            payee.setBalance(payee.getBalance().add(txn.getAmount()));
            accounts.save(payer);
            if (payee != payer) {
                accounts.save(payee);
            }

            ledgerService.postPayment(txn, payer, payee);
            txn.setStatus(PaymentStatus.SETTLED);
            txn.setFailureReason(null);
            txn.setNextRetryAt(null);
            txn.setBankReference("BNKLIVE-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
            txn.setSettledAt(LocalDateTime.now());
            txn.setUpdatedAt(LocalDateTime.now());
            txns.save(txn);
            audit.emit(txn.getUtr(), "BANK_APPROVED", response.getSource(), "SETTLED",
                    "Authorized by " + response.getSource() + ", ref " + txn.getBankReference()
                            + " | balances and double-entry ledger updated");
        } else if ("BANK_TIMEOUT_TRANSIENT".equals(outcome)) {
            if (txn.getRetryCount() < txn.getMaxRetries()) {
                int nextAttempt = txn.getRetryCount() + 1;
                LocalDateTime nextRetryAt = LocalDateTime.now().plusSeconds(2L * nextAttempt);
                txn.setStatus(PaymentStatus.RETRY_PENDING);
                txn.setFailureReason("BANK_TIMEOUT_TRANSIENT");
                txn.setRetryCount(nextAttempt);
                txn.setNextRetryAt(nextRetryAt);
                txn.setUpdatedAt(LocalDateTime.now());
                txns.save(txn);

                RetryAttempt attempt = new RetryAttempt();
                attempt.setUtr(txn.getUtr());
                attempt.setAttemptNo(nextAttempt);
                attempt.setScheduledAt(nextRetryAt);
                attempt.setOutcome("SCHEDULED");
                attempt.setErrorCode("BANK_TIMEOUT_TRANSIENT");
                retries.save(attempt);

                audit.emit(txn.getUtr(), "RETRY_SCHEDULED", "KAFKA:upi.payment.retries", "RETRY_PENDING",
                        "Attempt " + nextAttempt + "/" + txn.getMaxRetries() + " scheduled for " + nextRetryAt);
            } else {
                markFailed(txn, "MAX_RETRIES_EXHAUSTED", response.getSource());
            }
        } else {
            markFailed(txn, outcome, response.getSource());
        }
        ack.acknowledge();
    }

    private void markFailed(PaymentTransaction txn, String reason, String source) {
        txn.setStatus(PaymentStatus.FAILED);
        txn.setFailureReason(reason);
        txn.setNextRetryAt(null);
        txn.setUpdatedAt(LocalDateTime.now());
        txns.save(txn);
        audit.emit(txn.getUtr(), "BANK_DECLINED", source, "FAILED", reason);
    }
}
