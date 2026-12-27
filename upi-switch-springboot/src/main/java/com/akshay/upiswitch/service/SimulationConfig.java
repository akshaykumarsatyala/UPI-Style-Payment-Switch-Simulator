package com.akshay.upiswitch.service;

import com.akshay.upiswitch.dto.SimulatorConfigRequest;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/** Runtime knobs for the simulated remitting / beneficiary bank hosts. */
@Component
public class SimulationConfig {
    private volatile double failureRate = 0.15;
    private volatile int latencyMs = 180;
    private volatile boolean forceFailure = false;
    private volatile String forcedUtr = null;

    public Map<String, Object> snapshot() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("failureRate", failureRate);
        m.put("latencyMs", latencyMs);
        m.put("forceFailure", forceFailure);
        m.put("forcedUtr", forcedUtr);
        return m;
    }

    public void update(SimulatorConfigRequest req) {
        if (req.getFailureRate() != null) {
            if (req.getFailureRate() < 0 || req.getFailureRate() > 1) {
                throw new IllegalArgumentException("failureRate must be between 0 and 1");
            }
            this.failureRate = req.getFailureRate();
        }
        if (req.getLatencyMs() != null) {
            if (req.getLatencyMs() < 0 || req.getLatencyMs() > 5000) {
                throw new IllegalArgumentException("latencyMs must be between 0 and 5000");
            }
            this.latencyMs = req.getLatencyMs();
        }
        if (req.getForceFailure() != null) {
            this.forceFailure = req.getForceFailure();
        }
        if (req.getForcedUtr() != null) {
            this.forcedUtr = req.getForcedUtr().isBlank() ? null : req.getForcedUtr().trim();
        }
    }

    public int getLatencyMs() { return latencyMs; }

    /**
     * Deterministic outcome per (UTR, attempt) so behaviour is reproducible.
     * Retries have a reduced failure probability and eventually succeed.
     */
    public String decideBankOutcome(String utr, int attemptNo) {
        if (forcedUtr != null && forcedUtr.equals(utr) && attemptNo == 0) {
            return "BANK_TIMEOUT_TRANSIENT";
        }
        if (forceFailure && attemptNo == 0) {
            return "BANK_DECLINED_BENEFICIARY_HOST_DOWN";
        }
        double effectiveRate = failureRate / (attemptNo + 1.0);
        int bucket = Math.abs(stableHash(utr + ":" + attemptNo) % 1000);
        if (bucket < effectiveRate * 1000) {
            return (bucket % 3 == 0) ? "BANK_DECLINED_INSUFFICIENT_FUNDS" : "BANK_TIMEOUT_TRANSIENT";
        }
        return "BANK_APPROVED";
    }

    private int stableHash(String s) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            int value = 0;
            for (int i = 0; i < 4; i++) {
                value = (value << 8) | (digest[i] & 0xff);
            }
            return value;
        } catch (Exception e) {
            return s.hashCode();
        }
    }
}
