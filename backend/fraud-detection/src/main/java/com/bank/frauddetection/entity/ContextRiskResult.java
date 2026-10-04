package com.bank.frauddetection.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Stores the result of Layer 5 Context Risk Analysis for one transaction.
 * Created synchronously before the Risk Assessment Agent runs.
 */
@Entity
@Table(name = "context_risk_results")
public class ContextRiskResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long transactionId;

    private Long bankId;

    @Column(nullable = false)
    private int transactionHistoryScore;

    @Column(nullable = false)
    private int customerBehaviourScore;

    @Column(nullable = false)
    private int beneficiaryHistoryScore;

    @Column(nullable = false)
    private int deviceLocationScore;

    @Column(nullable = false)
    private int timeAnalysisScore;

    /** Combined context risk score: sum of all sub-scores, clamped 0–100. */
    @Column(nullable = false)
    private int contextRiskScore;

    /** Comma-separated list of context flags, e.g. "REPEAT_CUSTOMER,KNOWN_DEVICE". */
    @Column(columnDefinition = "TEXT")
    private String contextFlags;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    // ── getters / setters ───────────────────────────────────────────────────

    public Long getId() { return id; }

    public Long getTransactionId() { return transactionId; }
    public void setTransactionId(Long transactionId) { this.transactionId = transactionId; }

    public Long getBankId() { return bankId; }
    public void setBankId(Long bankId) { this.bankId = bankId; }

    public int getTransactionHistoryScore() { return transactionHistoryScore; }
    public void setTransactionHistoryScore(int s) { this.transactionHistoryScore = s; }

    public int getCustomerBehaviourScore() { return customerBehaviourScore; }
    public void setCustomerBehaviourScore(int s) { this.customerBehaviourScore = s; }

    public int getBeneficiaryHistoryScore() { return beneficiaryHistoryScore; }
    public void setBeneficiaryHistoryScore(int s) { this.beneficiaryHistoryScore = s; }

    public int getDeviceLocationScore() { return deviceLocationScore; }
    public void setDeviceLocationScore(int s) { this.deviceLocationScore = s; }

    public int getTimeAnalysisScore() { return timeAnalysisScore; }
    public void setTimeAnalysisScore(int s) { this.timeAnalysisScore = s; }

    public int getContextRiskScore() { return contextRiskScore; }
    public void setContextRiskScore(int contextRiskScore) { this.contextRiskScore = contextRiskScore; }

    public String getContextFlags() { return contextFlags; }
    public void setContextFlags(String contextFlags) { this.contextFlags = contextFlags; }

    public Instant getCreatedAt() { return createdAt; }

    /** Convenience: split comma-delimited flags into a list. */
    public List<String> getContextFlagList() {
        if (contextFlags == null || contextFlags.isBlank()) return new ArrayList<>();
        return Arrays.stream(contextFlags.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
    }
}
