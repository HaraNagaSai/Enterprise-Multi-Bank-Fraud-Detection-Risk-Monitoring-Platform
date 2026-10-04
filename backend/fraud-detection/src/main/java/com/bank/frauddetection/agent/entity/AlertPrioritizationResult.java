package com.bank.frauddetection.agent.entity;

import com.bank.frauddetection.agent.enums.AgentExecutionStatus;
import com.bank.frauddetection.agent.enums.AgentType;
import com.bank.frauddetection.agent.enums.AlertPriority;
import com.bank.frauddetection.agent.enums.RecommendedQueue;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

@Entity
@Table(name = "alert_prioritization_results")
public class AlertPrioritizationResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long bankId;

    @Column(nullable = false)
    private Long alertId;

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
    private AlertPriority priority;

    @Column(nullable = false)
    private int priorityScore;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private RecommendedQueue recommendedQueue;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reasonCodes;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String explanation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AgentExecutionStatus executionStatus;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }

    public Long getBankId() { return bankId; }
    public void setBankId(Long bankId) { this.bankId = bankId; }

    public Long getAlertId() { return alertId; }
    public void setAlertId(Long alertId) { this.alertId = alertId; }

    public AgentType getAgentType() { return agentType; }
    public void setAgentType(AgentType agentType) { this.agentType = agentType; }

    public String getLlmProvider() { return llmProvider; }
    public void setLlmProvider(String llmProvider) { this.llmProvider = llmProvider; }

    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }

    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }

    public AlertPriority getPriority() { return priority; }
    public void setPriority(AlertPriority priority) { this.priority = priority; }

    public int getPriorityScore() { return priorityScore; }
    public void setPriorityScore(int priorityScore) { this.priorityScore = priorityScore; }

    public RecommendedQueue getRecommendedQueue() { return recommendedQueue; }
    public void setRecommendedQueue(RecommendedQueue recommendedQueue) { this.recommendedQueue = recommendedQueue; }

    public String getReasonCodes() { return reasonCodes; }
    public void setReasonCodes(String reasonCodes) { this.reasonCodes = reasonCodes; }

    public List<String> getReasonCodesList() {
        if (reasonCodes == null || reasonCodes.isBlank()) return List.of();
        return Arrays.stream(reasonCodes.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    public AgentExecutionStatus getExecutionStatus() { return executionStatus; }
    public void setExecutionStatus(AgentExecutionStatus executionStatus) { this.executionStatus = executionStatus; }

    public Instant getCreatedAt() { return createdAt; }
}
