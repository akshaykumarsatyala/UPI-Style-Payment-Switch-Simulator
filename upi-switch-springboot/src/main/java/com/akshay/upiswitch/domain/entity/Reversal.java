package com.akshay.upiswitch.domain.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "reversals")
public class Reversal {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reversal_id", nullable = false, unique = true, length = 40)
    private String reversalId;

    @Column(nullable = false, unique = true, length = 40)
    private String utr;

    @Column(nullable = false, precision = 16, scale = 2)
    private BigDecimal amount;

    private String reason;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "bank_reference", length = 60)
    private String bankReference;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getReversalId() { return reversalId; }
    public void setReversalId(String reversalId) { this.reversalId = reversalId; }
    public String getUtr() { return utr; }
    public void setUtr(String utr) { this.utr = utr; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getBankReference() { return bankReference; }
    public void setBankReference(String bankReference) { this.bankReference = bankReference; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getProcessedAt() { return processedAt; }
    public void setProcessedAt(LocalDateTime processedAt) { this.processedAt = processedAt; }
}
