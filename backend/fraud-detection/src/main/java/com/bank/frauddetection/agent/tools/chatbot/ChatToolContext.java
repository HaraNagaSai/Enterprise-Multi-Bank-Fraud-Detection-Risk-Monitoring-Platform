package com.bank.frauddetection.agent.tools.chatbot;

/**
 * Security context for all chatbot tools.
 * bankId is ALWAYS derived from the authenticated security context — never from user input or LLM output.
 */
public record ChatToolContext(
        Long bankId,
        String actorUsername,
        Long transactionId,
        Long alertId,
        Long fraudCaseId
) {
    public static ChatToolContext of(Long bankId, String actorUsername,
                                     Long transactionId, Long alertId, Long fraudCaseId) {
        return new ChatToolContext(bankId, actorUsername, transactionId, alertId, fraudCaseId);
    }
}
