package com.bank.frauddetection.agent.dto;

public record TriggerAgentResponse(
        String status,
        String message,
        Long resourceId
) {

    public static TriggerAgentResponse accepted(String message, Long resourceId) {
        return new TriggerAgentResponse("ACCEPTED", message, resourceId);
    }
}
