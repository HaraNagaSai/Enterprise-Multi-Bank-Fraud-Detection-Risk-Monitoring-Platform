package com.bank.frauddetection.agent.tools;

/**
 * Value object holding the security context for an agent tool call.
 * bankId is ALWAYS derived from the authenticated security context — never from user input.
 */
public record ToolContext(
        Long bankId,
        Long branchId,
        Long transactionId,
        String actorUsername
) {

    /**
     * Convenience factory for constructing a context from authenticated principal data.
     */
    public static ToolContext of(Long bankId, Long branchId, Long transactionId, String actorUsername) {
        return new ToolContext(bankId, branchId, transactionId, actorUsername);
    }
}
