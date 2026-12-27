package com.akshay.upiswitch.service;

import com.akshay.upiswitch.config.KafkaTopicsConfig;
import com.akshay.upiswitch.domain.PaymentStatus;
import com.akshay.upiswitch.domain.entity.*;
import com.akshay.upiswitch.domain.repository.*;
import com.akshay.upiswitch.dto.PaymentInitiateRequest;
import com.akshay.upiswitch.dto.PaymentResponse;
import com.akshay.upiswitch.dto.ReverseRequest;
import com.akshay.upiswitch.dto.SwitchEvent;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class PaymentSwitchService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final PaymentTransactionRepository txns;
    private final UpiHandleRepository handles;
    private final UpiAccountRepository accounts;
    private final TransactionEventRepository events;
    private final RetryAttemptRepository retries;
    private final ReversalRepository reversals;
    private final LedgerEntryRepository ledger;
    private final VpaResolver resolver;
    private final KafkaProducerService producer;
    private final AuditService audit;

    public PaymentSwitchService(PaymentTransactionRepository txns,
                                UpiHandleRepository handles,
                                UpiAccountRepository accounts,
                                TransactionEventRepository events,
                                RetryAttemptRepository retries,
                                ReversalRepository reversals,
                                LedgerEntryRepository ledger,
                                VpaResolver resolver,
                                KafkaProducerService producer,
                                AuditService audit) {
        this.txns = txns;
        this.handles = handles;
        this.accounts = accounts;
        this.events = events;
        this.retries = retries;
        this.reversals = reversals;
        this.ledger = ledger;
        this.resolver = resolver;
        this.producer = producer;
        this.audit = audit;
    }

    @Transactional
    public PaymentResponse initiate(PaymentInitiateRequest req) {
        String clientTxnId = req.getClientTxnId().trim();
        String idemKey = (req.getIdempotencyKey() == null || req.getIdempotencyKey().isBlank())
                ? clientTxnId : req.getIdempotencyKey().trim();
        String payerVpa = req.getPayerVpa().trim().toLowerCase();
        String payeeVpa = req.getPayeeVpa().trim().toLowerCase();
        BigDecimal amount = req.getAmount().setScale(2, java.math.RoundingMode.HALF_UP);
        String note = req.getNote() == null ? "" : req.getNote().trim();

        // 1. Idempotency: replaying the same clientTxnId / idempotencyKey never debits twice.
        Optional<PaymentTransaction> existing = txns.findByClientTxnId(clientTxnId)
                .or(() -> txns.findByIdempotencyKey(idemKey));
        if (existing.isPresent()) {
            return PaymentResponse.from(existing.get(), true,
                    "Duplicate request detected: returned existing transaction without re-processing");
        }

        // 2. Duplicate-content detection (same payer/payee/amount/note within 120s with a new clientTxnId).
        String requestHash = sha256(payerVpa + "|" + payeeVpa + "|" + amount.toPlainString() + "|" + note);
        Optional<PaymentTransaction> recentDuplicate = txns.findFirstByRequestHashAndCreatedAtAfterOrderByCreatedAtDesc(
                requestHash, LocalDateTime.now().minusSeconds(120));
        if (recentDuplicate.isPresent()) {
            throw new IllegalStateException("Duplicate payment content detected within 120 seconds (existing UTR: "
                    + recentDuplicate.get().getUtr() + "). Re-send with the original clientTxnId to obtain the idempotent result.");
        }

        // 3. VPA resolution and validation.
        UpiHandle payerHandle = resolver.handle(payerVpa);
        UpiHandle payeeHandle = resolver.handle(payeeVpa);
        UpiAccount payerAccount = accounts.findById(payerHandle.getAccountId()).orElseThrow();
        UpiAccount payeeAccount = accounts.findById(payeeHandle.getAccountId()).orElseThrow();
        if (!Boolean.TRUE.equals(payerHandle.getActive()) || !Boolean.TRUE.equals(payerAccount.getActive())) {
            throw new IllegalArgumentException("Payer VPA / account is inactive: " + payerVpa);
        }
        if (!Boolean.TRUE.equals(payeeHandle.getActive()) || !Boolean.TRUE.equals(payeeAccount.getActive())) {
            throw new IllegalArgumentException("Payee VPA / account is inactive: " + payeeVpa);
        }
        if (payerVpa.equals(payeeVpa)) {
            throw new IllegalArgumentException("Payer and payee VPA cannot be the same");
        }

        PaymentTransaction txn = new PaymentTransaction();
        txn.setUtr(generateUtr());
        txn.setClientTxnId(clientTxnId);
        txn.setIdempotencyKey(idemKey);
        txn.setRequestHash(requestHash);
        txn.setPayerVpa(payerVpa);
        txn.setPayeeVpa(payeeVpa);
        txn.setPayerBankCode(payerAccount.getBankCode());
        txn.setPayeeBankCode(payeeAccount.getBankCode());
        txn.setAmount(amount);
        txn.setCurrency("INR");
        txn.setNote(note);
        txn.setRetryCount(0);
        txn.setMaxRetries(3);
        txn.setIsRetry(false);
        txn.setCreatedAt(LocalDateTime.now());
        txn.setUpdatedAt(LocalDateTime.now());

        // 4. Immediate local balance check (a decline is recorded as a failed switch transaction).
        if (payerAccount.getBalance().compareTo(amount) < 0) {
            txn.setStatus(PaymentStatus.FAILED);
            txn.setFailureReason("INSUFFICIENT_FUNDS");
            txns.save(txn);
            audit.emit(txn.getUtr(), "BANK_DECLINED", "SWITCH:PRE_AUTH", "FAILED",
                    "Insufficient balance in " + payerAccount.getAccountNo());
            return PaymentResponse.from(txn, false, "Declined: payer balance is less than transaction amount");
        }

        txn.setStatus(PaymentStatus.INITIATED);
        txns.save(txn);
        audit.emit(txn.getUtr(), "PAYMENT_INITIATED", "SWITCH:API", "INITIATED",
                "Client " + clientTxnId + " routed " + txn.getPayerBankCode() + " -> " + txn.getPayeeBankCode()
                        + " | " + payerVpa + " -> " + payeeVpa + " | INR " + amount);

        // 5. Publish to Kafka for asynchronous bank authorization.
        SwitchEvent event = SwitchEvent.of("PAYMENT_REQUEST", txn.getUtr(), "SWITCH", "INITIATED");
        event.setAmount(amount);
        event.setPayerVpa(payerVpa);
        event.setPayeeVpa(payeeVpa);
        event.setPayerBankCode(txn.getPayerBankCode());
        event.setPayeeBankCode(txn.getPayeeBankCode());
        event.setClientTxnId(clientTxnId);
        producer.send(KafkaTopicsConfig.PAYMENT_REQUESTS, txn.getUtr(), event);

        return PaymentResponse.from(txn, false,
                "Accepted by switch and published to Kafka topic " + KafkaTopicsConfig.PAYMENT_REQUESTS);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(String utr) {
        PaymentTransaction t = txns.findByUtr(utr)
                .orElseThrow(() -> new NoSuchElementException("Transaction not found: " + utr));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("transaction", t);
        m.put("events", events.findByUtrOrderByCreatedAtAsc(utr));
        m.put("retries", retries.findByUtrOrderByAttemptNoAsc(utr));
        m.put("reversal", reversals.findByUtr(utr).orElse(null));
        m.put("ledger", ledger.findByUtrOrderByCreatedAtAsc(utr));
        return m;
    }

    @Transactional(readOnly = true)
    public List<PaymentTransaction> list(String status, int limit) {
        PageRequest page = PageRequest.of(0, Math.min(Math.max(limit, 1), 200));
        if (status != null && !status.isBlank()) {
            return txns.findByStatusOrderByCreatedAtDesc(PaymentStatus.valueOf(status.toUpperCase()), page);
        }
        return txns.findAllByOrderByCreatedAtDesc(page);
    }

    @Transactional
    public Map<String, Object> requestReversal(String utr, ReverseRequest req) {
        PaymentTransaction t = txns.findByUtr(utr)
                .orElseThrow(() -> new NoSuchElementException("Transaction not found: " + utr));
        if (t.getStatus() != PaymentStatus.SETTLED) {
            throw new IllegalStateException("Only SETTLED payments can be reversed; current status is " + t.getStatus());
        }
        if (reversals.findByUtr(utr).isPresent()) {
            throw new IllegalStateException("A reversal already exists for UTR " + utr);
        }
        Reversal r = new Reversal();
        r.setReversalId("REV-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        r.setUtr(utr);
        r.setAmount(t.getAmount());
        r.setReason(req.getReason());
        r.setStatus("PENDING");
        r.setCreatedAt(LocalDateTime.now());
        reversals.save(r);

        SwitchEvent event = SwitchEvent.of("REVERSAL_REQUESTED", utr, "SWITCH:API", "PENDING");
        event.setAmount(t.getAmount());
        event.setReason(req.getReason());
        producer.send(KafkaTopicsConfig.REVERSAL_REQUESTS, utr, event);
        audit.emit(utr, "REVERSAL_REQUESTED", "SWITCH:API", "PENDING", "Reason: " + req.getReason());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("reversal", r);
        out.put("message", "Reversal queued on Kafka topic " + KafkaTopicsConfig.REVERSAL_REQUESTS);
        return out;
    }

    private String generateUtr() {
        StringBuilder sb = new StringBuilder("UTR");
        sb.append(LocalDate.now().format(DATE_FMT));
        for (int i = 0; i < 8; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }

    private String sha256(String s) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : bytes) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
