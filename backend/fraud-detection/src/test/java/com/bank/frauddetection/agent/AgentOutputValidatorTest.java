package com.bank.frauddetection.agent;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bank.frauddetection.agent.validation.AgentOutputValidator;
import com.bank.frauddetection.agent.validation.InvalidAgentOutputException;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for AgentOutputValidator — no Spring context needed.
 * Covers all 14 scenarios required by the spec.
 */
class AgentOutputValidatorTest {

    private AgentOutputValidator validator;

    // ── canonical valid inputs ───────────────────────────────────────────────

    private static final String VALID_RISK_JSON =
            "{\"riskLevel\":\"HIGH\","
            + "\"recommendedAction\":\"BLOCK\","
            + "\"confidence\":0.91,"
            + "\"reasonCodes\":[\"NEW_BENEFICIARY\",\"NEW_DEVICE\"],"
            + "\"explanation\":\"High-risk transaction with multiple indicators.\","
            + "\"evidence\":[\"new device\",\"new beneficiary\"],"
            + "\"requiresHumanReview\":true}";

    private static final String VALID_PRIORITY_JSON =
            "{\"priority\":\"CRITICAL\","
            + "\"priorityScore\":94,"
            + "\"recommendedQueue\":\"IMMEDIATE_REVIEW\","
            + "\"reasonCodes\":[\"HIGH_RISK\",\"REPEATED_ALERTS\"],"
            + "\"explanation\":\"Multiple high-risk indicators require immediate attention.\"}";

    @BeforeEach
    void setUp() {
        validator = new AgentOutputValidator();
    }

    // ════════════════════════════════════════════════════════════════════════
    // Risk Assessment — positive
    // ════════════════════════════════════════════════════════════════════════

    @Test
    void validRiskAssessmentJson_parsesAllFieldsCorrectly() {
        JsonNode node = assertDoesNotThrow(() -> validator.validateRiskAssessment(VALID_RISK_JSON));
        assertNotNull(node);
        assertEquals("HIGH", node.get("riskLevel").asText());
        assertEquals("BLOCK", node.get("recommendedAction").asText());
        assertEquals(0.91, node.get("confidence").asDouble(), 0.001);
        assertTrue(node.get("requiresHumanReview").asBoolean());
        assertTrue(node.get("reasonCodes").isArray());
        assertEquals(2, node.get("reasonCodes").size());
        assertEquals("NEW_BENEFICIARY", node.get("reasonCodes").get(0).asText());
    }

    @Test
    void markdownFencesWithLangTag_areStrippedAndParsedCorrectly() {
        String fenced = "```json\n" + VALID_RISK_JSON + "\n```";
        JsonNode node = assertDoesNotThrow(() -> validator.validateRiskAssessment(fenced));
        assertNotNull(node);
        assertEquals("HIGH", node.get("riskLevel").asText());
    }

    @Test
    void markdownFencesWithoutLangTag_areStrippedCorrectly() {
        String fenced = "```\n" + VALID_RISK_JSON + "\n```";
        JsonNode node = assertDoesNotThrow(() -> validator.validateRiskAssessment(fenced));
        assertNotNull(node);
        assertEquals("BLOCK", node.get("recommendedAction").asText());
    }

    // ════════════════════════════════════════════════════════════════════════
    // Risk Assessment — negative: missing required fields
    // ════════════════════════════════════════════════════════════════════════

    @Test
    void missingRiskLevel_throwsInvalidAgentOutputException() {
        String json = "{\"recommendedAction\":\"BLOCK\",\"confidence\":0.9,"
                + "\"reasonCodes\":[\"X\"],\"explanation\":\"ok\",\"requiresHumanReview\":true}";
        InvalidAgentOutputException ex = assertThrows(InvalidAgentOutputException.class,
                () -> validator.validateRiskAssessment(json));
        assertTrue(ex.getMessage().contains("riskLevel"));
    }

    @Test
    void invalidRiskLevelValue_throwsWithHelpfulMessage() {
        String json = "{\"riskLevel\":\"EXTREME\",\"recommendedAction\":\"BLOCK\",\"confidence\":0.9,"
                + "\"reasonCodes\":[\"X\"],\"explanation\":\"ok\",\"requiresHumanReview\":true}";
        InvalidAgentOutputException ex = assertThrows(InvalidAgentOutputException.class,
                () -> validator.validateRiskAssessment(json));
        assertTrue(ex.getMessage().contains("EXTREME"),
                "Exception message should contain the invalid value");
    }

    @Test
    void confidenceAboveOne_throwsInvalidAgentOutputException() {
        String json = "{\"riskLevel\":\"HIGH\",\"recommendedAction\":\"BLOCK\",\"confidence\":1.5,"
                + "\"reasonCodes\":[\"X\"],\"explanation\":\"ok\",\"requiresHumanReview\":true}";
        assertThrows(InvalidAgentOutputException.class,
                () -> validator.validateRiskAssessment(json));
    }

    @Test
    void confidenceBelowZero_throwsInvalidAgentOutputException() {
        String json = "{\"riskLevel\":\"HIGH\",\"recommendedAction\":\"BLOCK\",\"confidence\":-0.1,"
                + "\"reasonCodes\":[\"X\"],\"explanation\":\"ok\",\"requiresHumanReview\":true}";
        assertThrows(InvalidAgentOutputException.class,
                () -> validator.validateRiskAssessment(json));
    }

    @Test
    void emptyReasonCodes_throwsInvalidAgentOutputException() {
        String json = "{\"riskLevel\":\"HIGH\",\"recommendedAction\":\"BLOCK\",\"confidence\":0.9,"
                + "\"reasonCodes\":[],\"explanation\":\"ok\",\"requiresHumanReview\":true}";
        InvalidAgentOutputException ex = assertThrows(InvalidAgentOutputException.class,
                () -> validator.validateRiskAssessment(json));
        assertTrue(ex.getMessage().contains("reasonCodes"));
    }

    @Test
    void blankExplanation_throwsInvalidAgentOutputException() {
        String json = "{\"riskLevel\":\"HIGH\",\"recommendedAction\":\"BLOCK\",\"confidence\":0.9,"
                + "\"reasonCodes\":[\"X\"],\"explanation\":\"\",\"requiresHumanReview\":true}";
        InvalidAgentOutputException ex = assertThrows(InvalidAgentOutputException.class,
                () -> validator.validateRiskAssessment(json));
        assertTrue(ex.getMessage().contains("explanation"));
    }

    @Test
    void jsonArray_notObject_throwsInvalidAgentOutputException() {
        assertThrows(InvalidAgentOutputException.class,
                () -> validator.validateRiskAssessment("[1,2,3]"));
    }

    @Test
    void invalidRecommendedAction_throwsInvalidAgentOutputException() {
        String json = "{\"riskLevel\":\"HIGH\",\"recommendedAction\":\"FREEZE\",\"confidence\":0.9,"
                + "\"reasonCodes\":[\"X\"],\"explanation\":\"ok\",\"requiresHumanReview\":true}";
        InvalidAgentOutputException ex = assertThrows(InvalidAgentOutputException.class,
                () -> validator.validateRiskAssessment(json));
        assertTrue(ex.getMessage().contains("FREEZE"));
    }

    // ════════════════════════════════════════════════════════════════════════
    // Prioritization — positive
    // ════════════════════════════════════════════════════════════════════════

    @Test
    void validPrioritizationJson_parsesAllFieldsCorrectly() {
        JsonNode node = assertDoesNotThrow(() -> validator.validatePrioritization(VALID_PRIORITY_JSON));
        assertNotNull(node);
        assertEquals("CRITICAL", node.get("priority").asText());
        assertEquals(94, node.get("priorityScore").asInt());
        assertEquals("IMMEDIATE_REVIEW", node.get("recommendedQueue").asText());
        assertTrue(node.get("reasonCodes").isArray());
        assertEquals(2, node.get("reasonCodes").size());
    }

    // ════════════════════════════════════════════════════════════════════════
    // Prioritization — negative
    // ════════════════════════════════════════════════════════════════════════

    @Test
    void priorityScoreAbove100_throwsInvalidAgentOutputException() {
        String json = "{\"priority\":\"HIGH\",\"priorityScore\":150,"
                + "\"recommendedQueue\":\"STANDARD_REVIEW\","
                + "\"reasonCodes\":[\"X\"],\"explanation\":\"ok\"}";
        assertThrows(InvalidAgentOutputException.class,
                () -> validator.validatePrioritization(json));
    }

    @Test
    void priorityScoreBelow0_throwsInvalidAgentOutputException() {
        String json = "{\"priority\":\"HIGH\",\"priorityScore\":-1,"
                + "\"recommendedQueue\":\"STANDARD_REVIEW\","
                + "\"reasonCodes\":[\"X\"],\"explanation\":\"ok\"}";
        assertThrows(InvalidAgentOutputException.class,
                () -> validator.validatePrioritization(json));
    }

    @Test
    void invalidPriorityValue_throwsWithHelpfulMessage() {
        String json = "{\"priority\":\"EXTREME\",\"priorityScore\":50,"
                + "\"recommendedQueue\":\"STANDARD_REVIEW\","
                + "\"reasonCodes\":[\"X\"],\"explanation\":\"ok\"}";
        InvalidAgentOutputException ex = assertThrows(InvalidAgentOutputException.class,
                () -> validator.validatePrioritization(json));
        assertTrue(ex.getMessage().contains("EXTREME"));
    }

    @Test
    void invalidRecommendedQueue_throwsInvalidAgentOutputException() {
        String json = "{\"priority\":\"HIGH\",\"priorityScore\":50,"
                + "\"recommendedQueue\":\"WAIT_AND_SEE\","
                + "\"reasonCodes\":[\"X\"],\"explanation\":\"ok\"}";
        InvalidAgentOutputException ex = assertThrows(InvalidAgentOutputException.class,
                () -> validator.validatePrioritization(json));
        assertTrue(ex.getMessage().contains("WAIT_AND_SEE"));
    }

    // ════════════════════════════════════════════════════════════════════════
    // stripFences utility
    // ════════════════════════════════════════════════════════════════════════

    @Test
    void stripFences_nullInput_returnsEmptyString() {
        assertEquals("", AgentOutputValidator.stripFences(null));
    }

    @Test
    void stripFences_noFences_returnsTrimmedOriginal() {
        assertEquals("{}", AgentOutputValidator.stripFences("  {}  "));
    }

    @Test
    void stripFences_withJsonFence_returnsOnlyJson() {
        String input = "```json\n{\"key\":\"value\"}\n```";
        String result = AgentOutputValidator.stripFences(input);
        assertEquals("{\"key\":\"value\"}", result);
    }
}
