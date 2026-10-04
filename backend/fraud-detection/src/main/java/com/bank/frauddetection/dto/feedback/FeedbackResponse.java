package com.bank.frauddetection.dto.feedback;

import com.bank.frauddetection.entity.FeedbackEntry;
import com.bank.frauddetection.enums.AnalystVerdict;
import java.math.BigDecimal;
import java.time.Instant;

public record FeedbackResponse(
        Long id,
        Long transactionId,
        Long fraudCaseId,
        Long bankId,
        Long analystUserId,
        String originalDecision,
        AnalystVerdict analystVerdict,
        BigDecimal confidence,
        String notes,
        Integer mlRiskScore,
        String finalRiskLevel,
        String agentRiskLevel,
        Instant submittedAt
) {
    public static FeedbackResponse from(FeedbackEntry e) {
        return new FeedbackResponse(
                e.getId(), e.getTransactionId(), e.getFraudCaseId(),
                e.getBankId(), e.getAnalystUserId(), e.getOriginalDecision(),
                e.getAnalystVerdict(), e.getConfidence(), e.getNotes(),
                e.getMlRiskScore(), e.getFinalRiskLevel(), e.getAgentRiskLevel(),
                e.getSubmittedAt()
        );
    }
}
