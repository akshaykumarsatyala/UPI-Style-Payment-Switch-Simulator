package com.akshay.upiswitch.service;

import com.akshay.upiswitch.domain.entity.LedgerEntry;
import com.akshay.upiswitch.domain.entity.SettlementBatch;
import com.akshay.upiswitch.domain.repository.LedgerEntryRepository;
import com.akshay.upiswitch.domain.repository.SettlementBatchRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Groups settled switch ledger entries into per-bank settlement batches. */
@Service
public class SettlementService {
    private final LedgerEntryRepository ledger;
    private final SettlementBatchRepository batches;
    private final AuditService audit;

    public SettlementService(LedgerEntryRepository ledger, SettlementBatchRepository batches, AuditService audit) {
        this.ledger = ledger;
        this.batches = batches;
        this.audit = audit;
    }

    @Transactional
    public List<SettlementBatch> run() {
        List<LedgerEntry> pending = ledger.findByEntryTypeAndDirectionAndSettlementBatchIdIsNull("UPI_PAYMENT", "DR");
        Map<String, List<LedgerEntry>> byBank = new LinkedHashMap<>();
        for (LedgerEntry e : pending) {
            byBank.computeIfAbsent(e.getBankCode(), k -> new ArrayList<>()).add(e);
        }
        List<SettlementBatch> created = new ArrayList<>();
        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        for (Map.Entry<String, List<LedgerEntry>> group : byBank.entrySet()) {
            String batchId = "SET-" + group.getKey() + "-" + date + "-"
                    + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            BigDecimal net = BigDecimal.ZERO;
            for (LedgerEntry e : group.getValue()) {
                net = net.add(e.getAmount());
                e.setSettlementBatchId(batchId);
                ledger.save(e);
            }
            SettlementBatch b = new SettlementBatch();
            b.setBatchId(batchId);
            b.setBankCode(group.getKey());
            b.setNetAmount(net);
            b.setTxnCount(group.getValue().size());
            b.setStatus("SETTLED");
            b.setSettlementDate(LocalDate.now());
            batches.save(b);
            created.add(b);
            audit.emit(batchId, "SETTLEMENT_BATCH_CREATED", "SWITCH:SETTLEMENT", "SETTLED",
                    group.getKey() + ": " + group.getValue().size() + " entries, net INR " + net);
        }
        return created;
    }

    @Transactional(readOnly = true)
    public List<SettlementBatch> all() {
        return batches.findAllByOrderByCreatedAtDesc();
    }
}
