package com.akshay.upiswitch.listener;

import com.akshay.upiswitch.config.KafkaTopicsConfig;
import com.akshay.upiswitch.domain.PaymentStatus;
import com.akshay.upiswitch.domain.entity.PaymentTransaction;
import com.akshay.upiswitch.domain.entity.Reversal;
import com.akshay.upiswitch.domain.entity.UpiAccount;
import com.akshay.upiswitch.domain.repository.PaymentTransactionRepository;
import com.akshay.upiswitch.domain.repository.ReversalRepository;
import com.akshay.upiswitch.domain.repository.UpiAccountRepository;
import com.akshay.upiswitch.dto.SwitchEvent;
import com.akshay.upiswitch.service.AuditService;
import com.akshay.upiswitch.service.LedgerService;
import com.akshay.upiswitch.service.VpaResolver;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/** Processes approved reversals: restores balances and posts compensating ledger entries. */
@Component
public class ReversalListener {
    private final ReversalRepository reversals;
    private final PaymentTransactionRepository txns;
    private final UpiAccountRepository accounts;
    private final VpaResolver resolver;
    private final LedgerService ledgerService;
    private final AuditService audit;

    public ReversalListener(ReversalRepository reversals,
                            PaymentTransactionRepository txns,
                            UpiAccountRepository accounts,
                            VpaResolver resolver,
                            LedgerService ledgerService,
                            AuditService audit) {
        this.reversals = reversals;
        this.txns = txns;
        this.accounts = accounts;
        this.resolver = resolver;
        this.ledgerService = ledgerService;
        this.audit = audit;
    }

    @Transactional
    @KafkaListener(topics = KafkaTopicsConfig.REVERSAL_REQUESTS,
            groupId = "upi-switch-reversal-processor")
    public void processReversal(SwitchEvent command, Acknowledgment ack) {
        Reversal r = reversals.findByUtr(command.getUtr()).orElse(null);
        PaymentTransaction txn = txns.findByUtr(command.getUtr()).orElse(null);
        if (r == null || txn == null || "PROCESSED".equals(r.getStatus())
                || txn.getStatus() == PaymentStatus.REVERSED) {
            ack.acknowledge();
            return;
        }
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
        if (payee.getBalance().compareTo(txn.getAmount()) < 0) {
            r.setStatus("FAILED");
            r.setProcessedAt(LocalDateTime.now());
            reversals.save(r);
            audit.emit(txn.getUtr(), "REVERSAL_FAILED", "KAFKA:upi.reversal.requests", "FAILED",
                    "Reversal " + r.getReversalId() + " failed: insufficient beneficiary balance");
            ack.acknowledge();
            return;
        }
        payer.setBalance(payer.getBalance().add(txn.getAmount()));
        payee.setBalance(payee.getBalance().subtract(txn.getAmount()));
        accounts.save(payer);
        if (payee != payer) {
            accounts.save(payee);
        }
        ledgerService.postReversal(txn, payer, payee, r.getReversalId());

        r.setStatus("PROCESSED");
        r.setBankReference("REVREF-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase());
        r.setProcessedAt(LocalDateTime.now());
        reversals.save(r);

        txn.setStatus(PaymentStatus.REVERSED);
        txn.setReversedAt(LocalDateTime.now());
        txn.setUpdatedAt(LocalDateTime.now());
        txns.save(txn);

        audit.emit(txn.getUtr(), "PAYMENT_REVERSED", "KAFKA:upi.reversal.requests", "REVERSED",
                "Reversal " + r.getReversalId() + " processed (" + r.getReason()
                        + "); funds credited back to " + txn.getPayerVpa());
        ack.acknowledge();
    }
}
