package com.bank.frauddetection.agent.dto;

import com.bank.frauddetection.agent.entity.AgentAssessment;
import com.bank.frauddetection.agent.enums.AgentExecutionStatus;
import com.bank.frauddetection.agent.enums.AgentRecommendedAction;
import com.bank.frauddetection.enums.RiskLevel;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record AgentRiskAssessmentResponse(
        Long id,
        Long transactionId,
        Long bankId,
        String agentType,
        String llmProvider,
        String modelName,
        String promptVersion,
        RiskLevel riskLevel,
        AgentRecommendedAction recommendedAction,
        BigDecimal confidence,
        List<String> reasonCodes,
        String explanation,
        List<String> evidence,
        boolean requiresHumanReview,
        AgentExecutionStatus executionStatus,
        Instant createdAt
) {

    public static AgentRiskAssessmentResponse fromEntity(AgentAssessment entity) {
        return new AgentRiskAssessmentResponse(
                entity.getId(),
                entity.getTransactionId(),
                entity.getBankId(),
                entity.getAgentType().name(),
                entity.getLlmProvider(),
                entity.getModelName(),
                entity.getPromptVersion(),
                entity.getRiskLevel(),
                entity.getRecommendedAction(),
                entity.getConfidence(),
                entity.getReasonCodesList(),
                entity.getExplanation(),
                entity.getEvidenceList(),
                entity.isRequiresHumanReview(),
                entity.getExecutionStatus(),
                entity.getCreatedAt()
        );
    }
}
