package com.bank.frauddetection.dto.context;

import com.bank.frauddetection.entity.ContextRiskResult;
import java.time.Instant;
import java.util.List;

public record ContextRiskResponse(
        Long id,
        Long transactionId,
        Long bankId,
        int transactionHistoryScore,
        int customerBehaviourScore,
        int beneficiaryHistoryScore,
        int deviceLocationScore,
        int timeAnalysisScore,
        int contextRiskScore,
        List<String> contextFlags,
        Instant createdAt
) {
    public static ContextRiskResponse from(ContextRiskResult e) {
        return new ContextRiskResponse(
                e.getId(),
                e.getTransactionId(),
                e.getBankId(),
                e.getTransactionHistoryScore(),
                e.getCustomerBehaviourScore(),
                e.getBeneficiaryHistoryScore(),
                e.getDeviceLocationScore(),
                e.getTimeAnalysisScore(),
                e.getContextRiskScore(),
                e.getContextFlagList(),
                e.getCreatedAt()
        );
    }
}
