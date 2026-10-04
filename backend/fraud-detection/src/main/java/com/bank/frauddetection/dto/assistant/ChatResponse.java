package com.bank.frauddetection.dto.assistant;

import java.util.List;

/**
 * Structured response from the Fraud Investigation Assistant.
 * answer      — plain-language explanation grounded in actual system data.
 * confidence  — 0.0–1.0 confidence from the LLM (null when LLM unavailable).
 * sources     — list of data sources used (e.g. "transaction", "risk_assessment").
 * requiresHumanReview — true if the underlying agent assessment flagged human review.
 */
public record ChatResponse(
        String answer,
        Double confidence,
        List<String> sources,
        boolean requiresHumanReview
) {

    /** Safe fallback when the LLM is unavailable or returns invalid output. */
    public static ChatResponse unavailable() {
        return new ChatResponse(
                "The AI explanation service is currently unavailable. " +
                "You can still view the underlying risk and alert data directly on this page.",
                null,
                List.of(),
                false
        );
    }

    /** Safe fallback for domain rejection (non-fraud question). */
    public static ChatResponse outOfScope() {
        return new ChatResponse(
                "I can only assist with fraud investigation and authorized platform information. " +
                "Please ask about transactions, alerts, fraud cases, or risk assessments.",
                null,
                List.of(),
                false
        );
    }

    /** Safe fallback when no data can be found (tenant isolation or missing record). */
    public static ChatResponse notFound() {
        return new ChatResponse(
                "The available system data does not contain enough information to answer that question. " +
                "The record may not exist or you may not have access to it.",
                null,
                List.of(),
                false
        );
    }
}
