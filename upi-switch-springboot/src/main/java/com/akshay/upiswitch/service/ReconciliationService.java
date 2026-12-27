package com.akshay.upiswitch.service;

import com.akshay.upiswitch.config.KafkaTopicsConfig;
import com.akshay.upiswitch.domain.PaymentStatus;
import com.akshay.upiswitch.domain.entity.*;
import com.akshay.upiswitch.domain.repository.*;
import com.akshay.upiswitch.dto.SwitchEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

/** Compares the switch double-entry ledger against the simulated NPCI/bank clearing file. */
@Service
public class ReconciliationService {
    private final LedgerEntryRepository ledger;
    private final BankStatementEntryRepository statement;
    private final PaymentTransactionRepository txns;
    private final ReconciliationRunRepository runs;
    private final ReconciliationBreakRepository breaks;
    private final KafkaProducerService producer;
    private final AuditService audit;

    public ReconciliationService(LedgerEntryRepository ledger,
                                 BankStatementEntryRepository statement,
                                 PaymentTransactionRepository txns,
                                 ReconciliationRunRepository runs,
                                 ReconciliationBreakRepository breaks,
                                 KafkaProducerService producer,
                                 AuditService audit) {
        this.ledger = ledger;
        this.statement = statement;
        this.txns = txns;
        this.runs = runs;
        this.breaks = breaks;
        this.producer = producer;
        this.audit = audit;
    }

    @Transactional
    public Map<String, Object> run(String notes) {
        Map<String, BigDecimal> switchByUtr = new LinkedHashMap<>();
        for (LedgerEntry e : ledger.findByEntryTypeAndDirection("UPI_PAYMENT", "DR")) {
            switchByUtr.merge(e.getUtr(), e.getAmount(), BigDecimal::add);
        }
        Map<String, List<BankStatementEntry>> bankByUtr = new LinkedHashMap<>();
        for (BankStatementEntry s : statement.findByDirection("DR")) {
            bankByUtr.computeIfAbsent(s.getUtr(), k -> new ArrayList<>()).add(s);
        }

        String runId = "REC-" + LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        int matched = 0;
        List<ReconciliationBreak> found = new ArrayList<>();

        for (Map.Entry<String, BigDecimal> entry : switchByUtr.entrySet()) {
            String utr = entry.getKey();
            BigDecimal switchAmount = entry.getValue().setScale(2, RoundingMode.HALF_UP);
            List<BankStatementEntry> bankRows = bankByUtr.get(utr);
            if (bankRows == null || bankRows.isEmpty()) {
                found.add(makeBreak(runId, utr, "MISSING_IN_BANK", switchAmount, null,
                        "Settled in switch ledger but absent from bank/NPCI statement"));
                continue;
            }
            BankStatementEntry bank = bankRows.get(0);
            BigDecimal bankAmount = bank.getAmount().setScale(2, RoundingMode.HALF_UP);
            if (switchAmount.compareTo(bankAmount) != 0) {
                found.add(makeBreak(runId, utr, "AMOUNT_MISMATCH", switchAmount, bankAmount,
                        "Switch ledger " + switchAmount + " vs bank statement " + bankAmount));
                continue;
            }
            PaymentTransaction txn = txns.findByUtr(utr).orElse(null);
            if ("REVERSED".equalsIgnoreCase(bank.getStatus()) && txn != null
                    && txn.getStatus() == PaymentStatus.SETTLED) {
                found.add(makeBreak(runId, utr, "STATUS_MISMATCH", switchAmount, bankAmount,
                        "Bank reports REVERSED while switch shows SETTLED"));
                continue;
            }
            matched++;
        }
        for (String bankUtr : bankByUtr.keySet()) {
            if (!switchByUtr.containsKey(bankUtr)) {
                BankStatementEntry first = bankByUtr.get(bankUtr).get(0);
                found.add(makeBreak(runId, bankUtr, "MISSING_IN_SWITCH", null, first.getAmount(),
                        "Present in bank statement but missing from switch ledger"));
            }
        }

        ReconciliationRun run = new ReconciliationRun();
        run.setRunId(runId);
        run.setRunAt(LocalDateTime.now());
        run.setTotalSwitchEntries(switchByUtr.size());
        run.setTotalBankEntries(bankByUtr.values().stream().mapToInt(List::size).sum());
        run.setMatchedCount(matched);
        run.setBreakCount(found.size());
        run.setStatus(found.isEmpty() ? "CLEAN" : "COMPLETED_WITH_BREAKS");
        run.setNotes(notes == null || notes.isBlank() ? "On-demand switch vs bank clearing reconciliation" : notes);
        runs.save(run);
        breaks.saveAll(found);

        SwitchEvent event = SwitchEvent.of("RECONCILIATION_COMPLETED", runId,
                "SWITCH:RECONCILIATION", run.getStatus());
        event.setReason("Matched " + matched + ", breaks " + found.size());
        producer.send(KafkaTopicsConfig.RECONCILIATION_EVENTS, runId, event);
        audit.emit(runId, "RECONCILIATION_COMPLETED", "KAFKA:upi.reconciliation.events",
                run.getStatus(), "Matched " + matched + " entries; " + found.size() + " breaks flagged");

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("run", run);
        out.put("breaks", found);
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> report() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("runs", runs.findAllByOrderByRunAtDesc());
        m.put("breaks", breaks.findAllByOrderByCreatedAtDesc());
        m.put("openBreaks", breaks.countByResolvedFalse());
        return m;
    }

    @Transactional
    public ReconciliationBreak resolve(Long id) {
        ReconciliationBreak b = breaks.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Reconciliation break not found: " + id));
        b.setResolved(true);
        return breaks.save(b);
    }

    private ReconciliationBreak makeBreak(String runId, String utr, String type,
                                          BigDecimal switchAmount, BigDecimal bankAmount, String reason) {
        ReconciliationBreak b = new ReconciliationBreak();
        b.setRunId(runId);
        b.setUtr(utr);
        b.setBreakType(type);
        b.setSwitchAmount(switchAmount);
        b.setBankAmount(bankAmount);
        b.setReason(reason);
        b.setResolved(false);
        return b;
    }
}
