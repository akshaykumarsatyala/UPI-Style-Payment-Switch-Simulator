package com.akshay.upiswitch.domain.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "reconciliation_runs")
public class ReconciliationRun {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id", nullable = false, unique = true, length = 40)
    private String runId;

    @Column(name = "run_at", nullable = false)
    private LocalDateTime runAt = LocalDateTime.now();

    @Column(name = "total_switch_entries")
    private Integer totalSwitchEntries;

    @Column(name = "total_bank_entries")
    private Integer totalBankEntries;

    @Column(name = "matched_count")
    private Integer matchedCount;

    @Column(name = "break_count")
    private Integer breakCount;

    @Column(nullable = false, length = 24)
    private String status;

    private String notes;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRunId() { return runId; }
    public void setRunId(String runId) { this.runId = runId; }
    public LocalDateTime getRunAt() { return runAt; }
    public void setRunAt(LocalDateTime runAt) { this.runAt = runAt; }
    public Integer getTotalSwitchEntries() { return totalSwitchEntries; }
    public void setTotalSwitchEntries(Integer totalSwitchEntries) { this.totalSwitchEntries = totalSwitchEntries; }
    public Integer getTotalBankEntries() { return totalBankEntries; }
    public void setTotalBankEntries(Integer totalBankEntries) { this.totalBankEntries = totalBankEntries; }
    public Integer getMatchedCount() { return matchedCount; }
    public void setMatchedCount(Integer matchedCount) { this.matchedCount = matchedCount; }
    public Integer getBreakCount() { return breakCount; }
    public void setBreakCount(Integer breakCount) { this.breakCount = breakCount; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
