package com.akshay.upiswitch.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Envelope published to all Kafka topics of the payment switch. */
public class SwitchEvent {
    private String eventId = UUID.randomUUID().toString();
    private String eventType;
    private String utr;
    private String source = "SWITCH";
    private String status;
    private BigDecimal amount;
    private String payerVpa;
    private String payeeVpa;
    private String payerBankCode;
    private String payeeBankCode;
    private String clientTxnId;
    private Integer retryCount = 0;
    private String reason;
    private LocalDateTime timestamp = LocalDateTime.now();

    public SwitchEvent() {
    }

    public static SwitchEvent of(String eventType, String utr, String source, String status) {
        SwitchEvent e = new SwitchEvent();
        e.eventType = eventType;
        e.utr = utr;
        e.source = source;
        e.status = status;
        return e;
    }

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public String getUtr() { return utr; }
    public void setUtr(String utr) { this.utr = utr; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getPayerVpa() { return payerVpa; }
    public void setPayerVpa(String payerVpa) { this.payerVpa = payerVpa; }
    public String getPayeeVpa() { return payeeVpa; }
    public void setPayeeVpa(String payeeVpa) { this.payeeVpa = payeeVpa; }
    public String getPayerBankCode() { return payerBankCode; }
    public void setPayerBankCode(String payerBankCode) { this.payerBankCode = payerBankCode; }
    public String getPayeeBankCode() { return payeeBankCode; }
    public void setPayeeBankCode(String payeeBankCode) { this.payeeBankCode = payeeBankCode; }
    public String getClientTxnId() { return clientTxnId; }
    public void setClientTxnId(String clientTxnId) { this.clientTxnId = clientTxnId; }
    public Integer getRetryCount() { return retryCount; }
    public void setRetryCount(Integer retryCount) { this.retryCount = retryCount; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
}
