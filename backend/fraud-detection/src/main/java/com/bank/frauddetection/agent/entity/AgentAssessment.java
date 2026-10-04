package com.bank.frauddetection.agent.entity;

import com.bank.frauddetection.agent.enums.AgentExecutionStatus;
import com.bank.frauddetection.agent.enums.AgentRecommendedAction;
import com.bank.frauddetection.agent.enums.AgentType;
import com.bank.frauddetection.enums.RiskLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

@Entity
@Table(name = "agent_assessments")
public class AgentAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long bankId;

    @Column(nullable = false)
    private Long transactionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AgentType agentType;

    @Column(length = 80)
    private String llmProvider;

    @Column(length = 120)
    private String modelName;

    @Column(length = 20)
    private String promptVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RiskLevel riskLevel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AgentRecommendedAction recommendedAction;

    @Column(precision = 5, scale = 4)
    private BigDecimal confidence;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reasonCodes;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String explanation;

    @Column(columnDefinition = "TEXT")
    private String evidence;

    @Column(nullable = false)
    private boolean requiresHumanReview = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AgentExecutionStatus executionStatus;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }

    public Long getBankId() { return bankId; }
    public void setBankId(Long bankId) { this.bankId = bankId; }

    public Long getTransactionId() { return transactionId; }
    public void setTransactionId(Long transactionId) { this.transactionId = transactionId; }

    public AgentType getAgentType() { return agentType; }
    public void setAgentType(AgentType agentType) { this.agentType = agentType; }

    public String getLlmProvider() { return llmProvider; }
    public void setLlmProvider(String llmProvider) { this.llmProvider = llmProvider; }

    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }

    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }

    public RiskLevel getRiskLevel() { return riskLevel; }
    public void setRiskLevel(RiskLevel riskLevel) { this.riskLevel = riskLevel; }

    public AgentRecommendedAction getRecommendedAction() { return recommendedAction; }
    public void setRecommendedAction(AgentRecommendedAction recommendedAction) { this.recommendedAction = recommendedAction; }

    public BigDecimal getConfidence() { return confidence; }
    public void setConfidence(BigDecimal confidence) { this.confidence = confidence; }

    public String getReasonCodes() { return reasonCodes; }
    public void setReasonCodes(String reasonCodes) { this.reasonCodes = reasonCodes; }

    public List<String> getReasonCodesList() {
        if (reasonCodes == null || reasonCodes.isBlank()) return List.of();
        return Arrays.stream(reasonCodes.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    public String getEvidence() { return evidence; }
    public void setEvidence(String evidence) { this.evidence = evidence; }

    public List<String> getEvidenceList() {
        if (evidence == null || evidence.isBlank()) return List.of();
        return Arrays.stream(evidence.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public boolean isRequiresHumanReview() { return requiresHumanReview; }
    public void setRequiresHumanReview(boolean requiresHumanReview) { this.requiresHumanReview = requiresHumanReview; }

    public AgentExecutionStatus getExecutionStatus() { return executionStatus; }
    public void setExecutionStatus(AgentExecutionStatus executionStatus) { this.executionStatus = executionStatus; }

    public Instant getCreatedAt() { return createdAt; }
}
