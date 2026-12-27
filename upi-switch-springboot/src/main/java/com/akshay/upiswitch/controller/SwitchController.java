package com.akshay.upiswitch.controller;

import com.akshay.upiswitch.config.KafkaTopicsConfig;
import com.akshay.upiswitch.domain.PaymentStatus;
import com.akshay.upiswitch.domain.entity.*;
import com.akshay.upiswitch.domain.repository.*;
import com.akshay.upiswitch.dto.SimulatorConfigRequest;
import com.akshay.upiswitch.service.ReconciliationService;
import com.akshay.upiswitch.service.SettlementService;
import com.akshay.upiswitch.service.SimulationConfig;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class SwitchController {
    private final PaymentTransactionRepository txns;
    private final TransactionEventRepository events;
    private final LedgerEntryRepository ledger;
    private final UpiHandleRepository handles;
    private final UpiAccountRepository accounts;
    private final BankRepository banks;
    private final ReconciliationBreakRepository breaks;
    private final ReconciliationService reconciliationService;
    private final SettlementService settlementService;
    private final SimulationConfig simulationConfig;
    private final String kafkaBootstrap;

    public SwitchController(PaymentTransactionRepository txns,
                            TransactionEventRepository events,
                            LedgerEntryRepository ledger,
                            UpiHandleRepository handles,
                            UpiAccountRepository accounts,
                            BankRepository banks,
                            ReconciliationBreakRepository breaks,
                            ReconciliationService reconciliationService,
                            SettlementService settlementService,
                            SimulationConfig simulationConfig,
                            @Value("${spring.kafka.bootstrap-servers:localhost:9092}") String kafkaBootstrap) {
        this.txns = txns;
        this.events = events;
        this.ledger = ledger;
        this.handles = handles;
        this.accounts = accounts;
        this.banks = banks;
        this.breaks = breaks;
        this.reconciliationService = reconciliationService;
        this.settlementService = settlementService;
        this.simulationConfig = simulationConfig;
        this.kafkaBootstrap = kafkaBootstrap;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> m = new LinkedHashMap<>();
        long startNs = System.nanoTime();
        try {
            long txnCount = txns.count();
            long latencyMs = Math.max(1L, Math.round((System.nanoTime() - startNs) / 1_000_000.0));
            m.put("status", "UP");
            m.put("service", "upi-payment-switch-simulator");
            m.put("database", "PostgreSQL UP");
            m.put("dbLatencyMs", latencyMs);
            m.put("kafka", kafkaBootstrap);
            m.put("transactions", txnCount);
            m.put("timestamp", java.time.LocalDateTime.now());
            return ResponseEntity.ok(m);
        } catch (Exception ex) {
            m.put("status", "DOWN");
            m.put("service", "upi-payment-switch-simulator");
            m.put("database", "PostgreSQL DOWN");
            m.put("timestamp", java.time.LocalDateTime.now());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(m);
        }
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        long startNs = System.nanoTime();
        long total = txns.count();
        long settled = txns.countByStatus(PaymentStatus.SETTLED);
        long failed = txns.countByStatus(PaymentStatus.FAILED);
        long retryPending = txns.countByStatus(PaymentStatus.RETRY_PENDING);
        long reversed = txns.countByStatus(PaymentStatus.REVERSED);
        long initiated = txns.countByStatus(PaymentStatus.INITIATED);
        BigDecimal volume = txns.sumAmountByStatus(PaymentStatus.SETTLED);
        long terminal = settled + failed + reversed;
        double successRate = terminal == 0 ? 0 : (100.0 * settled / terminal);
        List<Map<String, Object>> volumeByBank = new ArrayList<>();
        for (Object[] row : txns.summarizeByPayerBank(PaymentStatus.SETTLED)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("bankCode", row[0]);
            item.put("count", row[1]);
            item.put("volume", row[2]);
            volumeByBank.add(item);
        }
        long dbLatencyMs = Math.max(1L, Math.round((System.nanoTime() - startNs) / 1_000_000.0));

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalTransactions", total);
        m.put("settledCount", settled);
        m.put("failedCount", failed);
        m.put("retryPendingCount", retryPending);
        m.put("reversedCount", reversed);
        m.put("initiatedCount", initiated);
        m.put("settledVolume", volume);
        m.put("successRate", Math.round(successRate * 100.0) / 100.0);
        m.put("openReconciliationBreaks", breaks.countByResolvedFalse());
        m.put("ledgerEntries", ledger.count());
        m.put("activeVpas", handles.count());
        m.put("accounts", accounts.count());
        m.put("banks", banks.count());
        m.put("dbLatencyMs", dbLatencyMs);
        m.put("volumeByBank", volumeByBank);
        m.put("topics", List.of(KafkaTopicsConfig.PAYMENT_REQUESTS, KafkaTopicsConfig.BANK_RESPONSES,
                KafkaTopicsConfig.PAYMENT_RETRIES, KafkaTopicsConfig.REVERSAL_REQUESTS,
                KafkaTopicsConfig.PAYMENT_EVENTS, KafkaTopicsConfig.RECONCILIATION_EVENTS));
        m.put("simulator", simulationConfig.snapshot());
        m.put("recentEvents", events.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 12)));
        return m;
    }

    @GetMapping("/events")
    public List<TransactionEvent> events(@RequestParam(defaultValue = "40") int limit) {
        return events.findAllByOrderByCreatedAtDesc(PageRequest.of(0, Math.min(Math.max(limit, 1), 200)));
    }

    @GetMapping("/ledger")
    public List<LedgerEntry> ledger(@RequestParam(defaultValue = "60") int limit) {
        return ledger.findAllByOrderByCreatedAtDesc(PageRequest.of(0, Math.min(Math.max(limit, 1), 200)));
    }

    @GetMapping("/directory")
    public Map<String, Object> directory() {
        List<Map<String, Object>> safeAccounts = new ArrayList<>();
        for (UpiAccount a : accounts.findAll()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", a.getId());
            row.put("accountNo", maskAccountNo(a.getAccountNo()));
            row.put("bankCode", a.getBankCode());
            row.put("holderName", a.getHolderName());
            row.put("balance", a.getBalance());
            row.put("kycStatus", a.getKycStatus());
            row.put("active", a.getActive());
            row.put("createdAt", a.getCreatedAt());
            safeAccounts.add(row);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("banks", banks.findAll());
        m.put("accounts", safeAccounts);
        m.put("vpas", handles.findAllByOrderByVpaAsc());
        return m;
    }

    private String maskAccountNo(String accountNo) {
        if (accountNo == null || accountNo.length() <= 4) {
            return "••••";
        }
        return "••••" + accountNo.substring(accountNo.length() - 4);
    }

    @GetMapping("/settlements")
    public List<SettlementBatch> settlements() {
        return settlementService.all();
    }

    @PostMapping("/settlements/run")
    public List<SettlementBatch> runSettlement() {
        return settlementService.run();
    }

    @GetMapping("/simulator/config")
    public Map<String, Object> getConfig() {
        return simulationConfig.snapshot();
    }

    @PutMapping("/simulator/config")
    public ResponseEntity<Map<String, Object>> updateConfig(@Valid @RequestBody SimulatorConfigRequest req) {
        simulationConfig.update(req);
        return ResponseEntity.ok(simulationConfig.snapshot());
    }

    @GetMapping("/reconciliation/report")
    public Map<String, Object> reconciliationReport() {
        return reconciliationService.report();
    }
}
