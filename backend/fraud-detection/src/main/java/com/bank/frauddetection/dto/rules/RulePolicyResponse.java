package com.bank.frauddetection.dto.rules;

import com.bank.frauddetection.entity.RulePolicy;
import java.time.Instant;

public record RulePolicyResponse(
        Long id,
        Long bankId,
        String ruleKey,
        String description,
        int scoreDelta,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt
) {
    public static RulePolicyResponse from(RulePolicy p) {
        return new RulePolicyResponse(
                p.getId(), p.getBankId(), p.getRuleKey(),
                p.getDescription(), p.getScoreDelta(), p.isEnabled(),
                p.getCreatedAt(), p.getUpdatedAt()
        );
    }
}
