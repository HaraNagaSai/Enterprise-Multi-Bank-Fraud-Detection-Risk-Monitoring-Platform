package com.bank.frauddetection.agent.llm;

/**
 * Deterministic stub LLM provider for tests and disabled configurations.
 * Returns hardcoded valid JSON without making any HTTP calls.
 */
public class StubLLMProvider implements LLMProvider {

    private static final String RISK_ASSESSMENT_RESPONSE = """
            {
              "riskLevel": "HIGH",
              "recommendedAction": "REVIEW",
              "confidence": 0.85,
              "reasonCodes": ["HIGH_AMOUNT", "UNUSUAL_HOUR", "NEW_DEVICE"],
              "explanation": "Transaction exhibits multiple elevated-risk signals: large amount transferred outside normal hours from an unrecognised device.",
              "evidence": ["amount=50000", "hour=2", "knownDevice=false"],
              "requiresHumanReview": true
            }
            """;

    private static final String PRIORITIZATION_RESPONSE = """
            {
              "priority": "HIGH",
              "priorityScore": 78,
              "recommendedQueue": "IMMEDIATE_REVIEW",
              "reasonCodes": ["HIGH_RISK_SCORE", "LARGE_AMOUNT", "NEW_DEVICE"],
              "explanation": "Alert warrants immediate review due to high risk score combined with large transaction amount and unrecognised device."
            }
            """;

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        if (systemPrompt != null && systemPrompt.contains("prioritization")) {
            return PRIORITIZATION_RESPONSE;
        }
        return RISK_ASSESSMENT_RESPONSE;
    }

    @Override
    public String providerName() {
        return "stub";
    }

    @Override
    public String modelName() {
        return "stub-model";
    }
}
