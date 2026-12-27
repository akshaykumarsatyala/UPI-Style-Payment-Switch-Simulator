package com.akshay.upiswitch.service;

import com.akshay.upiswitch.domain.entity.BankStatementEntry;
import com.akshay.upiswitch.domain.entity.LedgerEntry;
import com.akshay.upiswitch.domain.entity.PaymentTransaction;
import com.akshay.upiswitch.domain.entity.UpiAccount;
import com.akshay.upiswitch.domain.repository.BankStatementEntryRepository;
import com.akshay.upiswitch.domain.repository.LedgerEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Double-entry ledger plus simulated NPCI/bank statement feed. */
@Service
public class LedgerService {
    private final LedgerEntryRepository ledger;
    private final BankStatementEntryRepository statement;

    public LedgerService(LedgerEntryRepository ledger,
                         BankStatementEntryRepository statement) {
        this.ledger = ledger;
        this.statement = statement;
    }

    @Transactional
    public void postPayment(PaymentTransaction txn, UpiAccount payer, UpiAccount payee) {
        String tag = "LIVE-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
        saveLedger("LED-DR-" + tag, txn.getUtr(), "ACC-" + payer.getAccountNo(), payer.getBankCode(),
                "DR", txn.getAmount(), "UPI_PAYMENT",
                "UPI debit " + txn.getPayerVpa() + " -> " + txn.getPayeeVpa());
        saveLedger("LED-CR-" + tag, txn.getUtr(), "ACC-" + payee.getAccountNo(), payee.getBankCode(),
                "CR", txn.getAmount(), "UPI_PAYMENT",
                "UPI credit from " + txn.getPayerVpa());
        recordStatement(txn, payer.getBankCode(), "DR", "POSTED", "NPCI-LIVE-" + tag);
    }

    @Transactional
    public void postReversal(PaymentTransaction txn, UpiAccount payer, UpiAccount payee, String reversalId) {
        String tag = "REV-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
        saveLedger("LED-RCR-" + tag, txn.getUtr(), "ACC-" + payer.getAccountNo(), payer.getBankCode(),
                "CR", txn.getAmount(), "UPI_REVERSAL", "Reversal " + reversalId + " credit back to payer");
        saveLedger("LED-RDR-" + tag, txn.getUtr(), "ACC-" + payee.getAccountNo(), payee.getBankCode(),
                "DR", txn.getAmount(), "UPI_REVERSAL", "Reversal " + reversalId + " debit from payee");
        recordStatement(txn, payer.getBankCode(), "CR", "POSTED", "NPCI-" + tag);
    }

    private void saveLedger(String entryId, String utr, String accountCode, String bankCode,
                            String direction, BigDecimal amount, String type, String description) {
        LedgerEntry e = new LedgerEntry();
        e.setEntryId(entryId);
        e.setUtr(utr);
        e.setAccountCode(accountCode);
        e.setBankCode(bankCode);
        e.setDirection(direction);
        e.setAmount(amount);
        e.setEntryType(type);
        e.setDescription(description);
        e.setCreatedAt(LocalDateTime.now());
        ledger.save(e);
    }

    private void recordStatement(PaymentTransaction txn, String bankCode,
                                 String direction, String status, String bankRef) {
        BankStatementEntry s = new BankStatementEntry();
        s.setBankRef(bankRef);
        s.setUtr(txn.getUtr());
        s.setBankCode(bankCode);
        s.setAmount(txn.getAmount());
        s.setDirection(direction);
        s.setStatus(status);
        s.setEntryDate(LocalDateTime.now());
        statement.save(s);
    }
}
