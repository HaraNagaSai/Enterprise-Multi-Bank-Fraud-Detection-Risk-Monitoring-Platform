package com.bank.frauddetection.dto.assistant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for POST /api/fraud-assistant/chat.
 * transactionId, alertId, fraudCaseId are optional context hints.
 * bankId is NEVER accepted here — it is always derived from the security context.
 */
public record ChatRequest(

        @NotBlank(message = "message must not be blank")
        @Size(max = 500, message = "message must not exceed 500 characters")
        String message,

        Long transactionId,

        Long alertId,

        Long fraudCaseId,

        /** Optional label for the current page context (e.g. "TX-1024"). Never trusted for data access. */
        @Size(max = 100, message = "sessionContext must not exceed 100 characters")
        String sessionContext
) {}
