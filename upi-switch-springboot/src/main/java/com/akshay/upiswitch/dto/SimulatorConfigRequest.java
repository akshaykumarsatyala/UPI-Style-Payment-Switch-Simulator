package com.akshay.upiswitch.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public class SimulatorConfigRequest {
    @DecimalMin(value = "0.0", message = "failureRate must be between 0 and 1")
    @DecimalMax(value = "1.0", message = "failureRate must be between 0 and 1")
    private Double failureRate;

    @Min(value = 0, message = "latencyMs must be between 0 and 5000")
    @Max(value = 5000, message = "latencyMs must be between 0 and 5000")
    private Integer latencyMs;

    private Boolean forceFailure;

    @Size(max = 40, message = "forcedUtr must be at most 40 characters")
    private String forcedUtr;

    public Double getFailureRate() { return failureRate; }
    public void setFailureRate(Double failureRate) { this.failureRate = failureRate; }
    public Integer getLatencyMs() { return latencyMs; }
    public void setLatencyMs(Integer latencyMs) { this.latencyMs = latencyMs; }
    public Boolean getForceFailure() { return forceFailure; }
    public void setForceFailure(Boolean forceFailure) { this.forceFailure = forceFailure; }
    public String getForcedUtr() { return forcedUtr; }
    public void setForcedUtr(String forcedUtr) { this.forcedUtr = forcedUtr; }
}
