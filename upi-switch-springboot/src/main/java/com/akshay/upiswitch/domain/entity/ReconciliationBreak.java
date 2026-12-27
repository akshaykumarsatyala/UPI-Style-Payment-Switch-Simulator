package com.akshay.upiswitch.domain.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "reconciliation_breaks")
public class ReconciliationBreak {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id", nullable = false, length = 40)
    private String runId;

    @Column(nullable = false, length = 40)
    private String utr;

    @Column(name = "break_type", nullable = false, length = 40)
    private String breakType;

    @Column(name = "switch_amount", precision = 16, scale = 2)
    private BigDecimal switchAmount;

    @Column(name = "bank_amount", precision = 16, scale = 2)
    private BigDecimal bankAmount;

    private String reason;

    @Column(nullable = false)
    private Boolean resolved = false;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRunId() { return runId; }
    public void setRunId(String runId) { this.runId = runId; }
    public String getUtr() { return utr; }
    public void setUtr(String utr) { this.utr = utr; }
    public String getBreakType() { return breakType; }
    public void setBreakType(String breakType) { this.breakType = breakType; }
    public BigDecimal getSwitchAmount() { return switchAmount; }
    public void setSwitchAmount(BigDecimal switchAmount) { this.switchAmount = switchAmount; }
    public BigDecimal getBankAmount() { return bankAmount; }
    public void setBankAmount(BigDecimal bankAmount) { this.bankAmount = bankAmount; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public Boolean getResolved() { return resolved; }
    public void setResolved(Boolean resolved) { this.resolved = resolved; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
