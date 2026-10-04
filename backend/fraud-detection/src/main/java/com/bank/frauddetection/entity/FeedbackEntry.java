package com.bank.frauddetection.entity;

import com.bank.frauddetection.enums.AnalystVerdict;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Records an analyst's final verdict on a transaction — feeds the
 * Layer 11 Feedback Loop for continuous model and rule improvement.
 */
@Entity
@Table(name = "feedback_entries")
public class FeedbackEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long transactionId;

    private Long fraudCaseId;

    private Long bankId;

    private Long analystUserId;

    @Column(nullable = false, length = 30)
    private String originalDecision;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AnalystVerdict analystVerdict;

    @Column(precision = 5, scale = 4)
    private BigDecimal confidence;

    @Column(columnDefinition = "TEXT")
    private String notes;

    private Integer mlRiskScore;

    @Column(length = 30)
    private String finalRiskLevel;

    @Column(length = 30)
    private String agentRiskLevel;

    @Column(nullable = false, updatable = false)
    private Instant submittedAt = Instant.now();

    // ── getters / setters ───────────────────────────────────────────────────

    public Long getId() { return id; }

    public Long getTransactionId() { return transactionId; }
    public void setTransactionId(Long transactionId) { this.transactionId = transactionId; }

    public Long getFraudCaseId() { return fraudCaseId; }
    public void setFraudCaseId(Long fraudCaseId) { this.fraudCaseId = fraudCaseId; }

    public Long getBankId() { return bankId; }
    public void setBankId(Long bankId) { this.bankId = bankId; }

    public Long getAnalystUserId() { return analystUserId; }
    public void setAnalystUserId(Long analystUserId) { this.analystUserId = analystUserId; }

    public String getOriginalDecision() { return originalDecision; }
    public void setOriginalDecision(String originalDecision) { this.originalDecision = originalDecision; }

    public AnalystVerdict getAnalystVerdict() { return analystVerdict; }
    public void setAnalystVerdict(AnalystVerdict analystVerdict) { this.analystVerdict = analystVerdict; }

    public BigDecimal getConfidence() { return confidence; }
    public void setConfidence(BigDecimal confidence) { this.confidence = confidence; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public Integer getMlRiskScore() { return mlRiskScore; }
    public void setMlRiskScore(Integer mlRiskScore) { this.mlRiskScore = mlRiskScore; }

    public String getFinalRiskLevel() { return finalRiskLevel; }
    public void setFinalRiskLevel(String finalRiskLevel) { this.finalRiskLevel = finalRiskLevel; }

    public String getAgentRiskLevel() { return agentRiskLevel; }
    public void setAgentRiskLevel(String agentRiskLevel) { this.agentRiskLevel = agentRiskLevel; }

    public Instant getSubmittedAt() { return submittedAt; }
}
