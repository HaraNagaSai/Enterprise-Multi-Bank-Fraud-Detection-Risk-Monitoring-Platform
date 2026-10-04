package com.bank.frauddetection.agent.validation;

import com.bank.frauddetection.agent.enums.AgentRecommendedAction;
import com.bank.frauddetection.agent.enums.AlertPriority;
import com.bank.frauddetection.agent.enums.RecommendedQueue;
import com.bank.frauddetection.enums.RiskLevel;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class AgentOutputValidator {

    private static final Logger log = LoggerFactory.getLogger(AgentOutputValidator.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Set<String> VALID_RISK_LEVELS = Arrays.stream(RiskLevel.values())
            .map(Enum::name).collect(Collectors.toSet());
    private static final Set<String> VALID_ACTIONS = Arrays.stream(AgentRecommendedAction.values())
            .map(Enum::name).collect(Collectors.toSet());
    private static final Set<String> VALID_PRIORITIES = Arrays.stream(AlertPriority.values())
            .map(Enum::name).collect(Collectors.toSet());
    private static final Set<String> VALID_QUEUES = Arrays.stream(RecommendedQueue.values())
            .map(Enum::name).collect(Collectors.toSet());

    /**
     * Validates risk assessment LLM output. Strips markdown fences, parses JSON,
     * validates required fields and enum values, validates confidence range.
     *
     * @return the parsed JsonNode on success
     * @throws InvalidAgentOutputException on any validation failure
     */
    public JsonNode validateRiskAssessment(String rawJson) {
        String json = stripFences(rawJson);
        JsonNode node = parseJson(json);

        requireField(node, "riskLevel");
        requireField(node, "recommendedAction");
        requireField(node, "confidence");
        requireField(node, "reasonCodes");
        requireField(node, "explanation");
        requireField(node, "requiresHumanReview");

        String riskLevel = node.get("riskLevel").asText();
        if (!VALID_RISK_LEVELS.contains(riskLevel)) {
            throw new InvalidAgentOutputException("Invalid riskLevel: " + riskLevel + ". Valid values: " + VALID_RISK_LEVELS);
        }

        String action = node.get("recommendedAction").asText();
        if (!VALID_ACTIONS.contains(action)) {
            throw new InvalidAgentOutputException("Invalid recommendedAction: " + action + ". Valid values: " + VALID_ACTIONS);
        }

        double confidence = node.get("confidence").asDouble(-1.0);
        if (confidence < 0.0 || confidence > 1.0) {
            throw new InvalidAgentOutputException("confidence must be between 0.0 and 1.0, got: " + confidence);
        }

        JsonNode reasonCodes = node.get("reasonCodes");
        if (!reasonCodes.isArray() || reasonCodes.isEmpty()) {
            throw new InvalidAgentOutputException("reasonCodes must be a non-empty array");
        }

        String explanation = node.get("explanation").asText();
        if (explanation == null || explanation.isBlank()) {
            throw new InvalidAgentOutputException("explanation must not be blank");
        }

        return node;
    }

    /**
     * Validates alert prioritization LLM output.
     *
     * @return the parsed JsonNode on success
     * @throws InvalidAgentOutputException on any validation failure
     */
    public JsonNode validatePrioritization(String rawJson) {
        String json = stripFences(rawJson);
        JsonNode node = parseJson(json);

        requireField(node, "priority");
        requireField(node, "priorityScore");
        requireField(node, "recommendedQueue");
        requireField(node, "reasonCodes");
        requireField(node, "explanation");

        String priority = node.get("priority").asText();
        if (!VALID_PRIORITIES.contains(priority)) {
            throw new InvalidAgentOutputException("Invalid priority: " + priority + ". Valid values: " + VALID_PRIORITIES);
        }

        String queue = node.get("recommendedQueue").asText();
        if (!VALID_QUEUES.contains(queue)) {
            throw new InvalidAgentOutputException("Invalid recommendedQueue: " + queue + ". Valid values: " + VALID_QUEUES);
        }

        int score = node.get("priorityScore").asInt(-1);
        if (score < 0 || score > 100) {
            throw new InvalidAgentOutputException("priorityScore must be between 0 and 100, got: " + score);
        }

        JsonNode reasonCodes = node.get("reasonCodes");
        if (!reasonCodes.isArray() || reasonCodes.isEmpty()) {
            throw new InvalidAgentOutputException("reasonCodes must be a non-empty array");
        }

        String explanation = node.get("explanation").asText();
        if (explanation == null || explanation.isBlank()) {
            throw new InvalidAgentOutputException("explanation must not be blank");
        }

        return node;
    }

    private JsonNode parseJson(String json) {
        try {
            JsonNode node = MAPPER.readTree(json);
            if (!node.isObject()) {
                throw new InvalidAgentOutputException("LLM output is not a JSON object");
            }
            return node;
        } catch (InvalidAgentOutputException e) {
            throw e;
        } catch (Exception e) {
            throw new InvalidAgentOutputException("Failed to parse LLM output as JSON: " + e.getMessage(), e);
        }
    }

    private void requireField(JsonNode node, String fieldName) {
        if (!node.has(fieldName) || node.get(fieldName).isNull()) {
            throw new InvalidAgentOutputException("Required field missing or null: " + fieldName);
        }
    }

    public static String stripFences(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline != -1) {
                trimmed = trimmed.substring(firstNewline + 1).trim();
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.lastIndexOf("```")).trim();
            }
        }
        return trimmed;
    }
}
