package com.bank.frauddetection.agent.dto;

import com.bank.frauddetection.agent.entity.AlertPrioritizationResult;
import com.bank.frauddetection.agent.enums.AgentExecutionStatus;
import com.bank.frauddetection.agent.enums.AlertPriority;
import com.bank.frauddetection.agent.enums.RecommendedQueue;
import java.time.Instant;
import java.util.List;

public record AlertPrioritizationResponse(
        Long id,
        Long alertId,
        Long bankId,
        String agentType,
        String llmProvider,
        String modelName,
        String promptVersion,
        AlertPriority priority,
        int priorityScore,
        RecommendedQueue recommendedQueue,
        List<String> reasonCodes,
        String explanation,
        AgentExecutionStatus executionStatus,
        Instant createdAt
) {

    public static AlertPrioritizationResponse fromEntity(AlertPrioritizationResult entity) {
        return new AlertPrioritizationResponse(
                entity.getId(),
                entity.getAlertId(),
                entity.getBankId(),
                entity.getAgentType().name(),
                entity.getLlmProvider(),
                entity.getModelName(),
                entity.getPromptVersion(),
                entity.getPriority(),
                entity.getPriorityScore(),
                entity.getRecommendedQueue(),
                entity.getReasonCodesList(),
                entity.getExplanation(),
                entity.getExecutionStatus(),
                entity.getCreatedAt()
        );
    }
}
