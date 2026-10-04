package com.bank.frauddetection.agent.validation;

import com.bank.frauddetection.dto.assistant.ChatResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Validates and parses the structured JSON response that the LLM returns for chatbot queries.
 * On any validation failure returns a safe {@link ChatResponse#unavailable()} fallback
 * rather than throwing — the chatbot must never crash the caller.
 *
 * Expected LLM output format:
 * {
 *   "answer": "...",
 *   "confidence": 0.88,
 *   "sources": ["transaction", "risk_assessment"],
 *   "requiresHumanReview": true
 * }
 */
@Component
public class ChatResponseValidator {

    private static final Logger log = LoggerFactory.getLogger(ChatResponseValidator.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Parses and validates raw LLM output. Always returns a non-null ChatResponse.
     * Falls back to {@link ChatResponse#unavailable()} on any error.
     */
    public ChatResponse validate(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            log.warn("CHAT_VALIDATOR empty LLM response");
            return ChatResponse.unavailable();
        }

        String json = AgentOutputValidator.stripFences(rawJson);

        JsonNode node;
        try {
            node = MAPPER.readTree(json);
            if (!node.isObject()) {
                log.warn("CHAT_VALIDATOR LLM output is not a JSON object");
                return ChatResponse.unavailable();
            }
        } catch (Exception e) {
            log.warn("CHAT_VALIDATOR failed to parse LLM output as JSON: {}", e.getMessage());
            return ChatResponse.unavailable();
        }

        // answer — required, non-blank
        JsonNode answerNode = node.get("answer");
        if (answerNode == null || answerNode.isNull() || answerNode.asText().isBlank()) {
            log.warn("CHAT_VALIDATOR missing or blank 'answer' field");
            return ChatResponse.unavailable();
        }
        String answer = answerNode.asText().trim();

        // confidence — optional, 0.0–1.0; default 0.5 if absent/invalid
        Double confidence = 0.5;
        JsonNode confNode = node.get("confidence");
        if (confNode != null && !confNode.isNull()) {
            double raw = confNode.asDouble(-1.0);
            if (raw >= 0.0 && raw <= 1.0) {
                confidence = raw;
            } else {
                log.debug("CHAT_VALIDATOR confidence out of range ({}), defaulting to 0.5", raw);
            }
        }

        // sources — optional array; default empty list
        List<String> sources = new ArrayList<>();
        JsonNode sourcesNode = node.get("sources");
        if (sourcesNode != null && sourcesNode.isArray()) {
            for (JsonNode s : sourcesNode) {
                String val = s.asText("").trim();
                if (!val.isBlank()) {
                    sources.add(val);
                }
            }
        }

        // requiresHumanReview — optional boolean; default false
        boolean requiresHumanReview = false;
        JsonNode reviewNode = node.get("requiresHumanReview");
        if (reviewNode != null && !reviewNode.isNull()) {
            requiresHumanReview = reviewNode.asBoolean(false);
        }

        return new ChatResponse(answer, confidence, List.copyOf(sources), requiresHumanReview);
    }
}
