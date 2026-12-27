package com.akshay.upiswitch.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class PaymentResponse {
    private String utr;
    private String clientTxnId;
    private String status;
    private BigDecimal amount;
    private String payerVpa;
    private String payeeVpa;
    private String note;
    private String bankReference;
    private Integer retryCount;
    private boolean duplicateDetected;
    private String message;
    private LocalDateTime createdAt;

    public String getUtr() { return utr; }
    public void setUtr(String utr) { this.utr = utr; }
    public String getClientTxnId() { return clientTxnId; }
    public void setClientTxnId(String clientTxnId) { this.clientTxnId = clientTxnId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getPayerVpa() { return payerVpa; }
    public void setPayerVpa(String payerVpa) { this.payerVpa = payerVpa; }
    public String getPayeeVpa() { return payeeVpa; }
    public void setPayeeVpa(String payeeVpa) { this.payeeVpa = payeeVpa; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public String getBankReference() { return bankReference; }
    public void setBankReference(String bankReference) { this.bankReference = bankReference; }
    public Integer getRetryCount() { return retryCount; }
    public void setRetryCount(Integer retryCount) { this.retryCount = retryCount; }
    public boolean isDuplicateDetected() { return duplicateDetected; }
    public void setDuplicateDetected(boolean duplicateDetected) { this.duplicateDetected = duplicateDetected; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public static PaymentResponse from(com.akshay.upiswitch.domain.entity.PaymentTransaction t,
                                       boolean duplicate, String message) {
        PaymentResponse r = new PaymentResponse();
        r.setUtr(t.getUtr());
        r.setClientTxnId(t.getClientTxnId());
        r.setStatus(t.getStatus().name());
        r.setAmount(t.getAmount());
        r.setPayerVpa(t.getPayerVpa());
        r.setPayeeVpa(t.getPayeeVpa());
        r.setNote(t.getNote());
        r.setBankReference(t.getBankReference());
        r.setRetryCount(t.getRetryCount());
        r.setDuplicateDetected(duplicate);
        r.setMessage(message);
        r.setCreatedAt(t.getCreatedAt());
        return r;
    }
}
