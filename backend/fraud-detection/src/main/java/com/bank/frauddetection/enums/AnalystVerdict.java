package com.bank.frauddetection.enums;

/**
 * Analyst verdict recorded in the Feedback Loop (Layer 11).
 * These feed back to model retraining and rule optimization.
 */
public enum AnalystVerdict {
    TRUE_POSITIVE,    // Fraud confirmed — ML + rules were correct
    FALSE_POSITIVE,   // Flagged as fraud but was legitimate
    TRUE_NEGATIVE,    // Correctly passed as clean
    FALSE_NEGATIVE,   // Missed — should have been blocked
    ESCALATED         // Sent to senior review / compliance
}
