package com.bank.frauddetection.agent.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * LLM provider that calls an Ollama-compatible HTTP endpoint.
 */
public class LocalLLMProvider implements LLMProvider {

    private static final Logger log = LoggerFactory.getLogger(LocalLLMProvider.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final RestClient restClient;
    private final String modelName;

    public LocalLLMProvider(String baseUrl, String modelName, long timeoutMs) {
        this.modelName = modelName;
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .requestInterceptor((request, body, execution) -> {
                    // timeout is handled via RestClient factory; this is a simple pass-through
                    return execution.execute(request, body);
                })
                .build();
    }

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        String combinedPrompt = "SYSTEM:\n" + systemPrompt + "\n\nUSER:\n" + userPrompt;
        String requestBody;
        try {
            requestBody = MAPPER.writeValueAsString(new OllamaRequest(modelName, combinedPrompt, false));
        } catch (Exception e) {
            log.warn("LLM_REQUEST_SERIALIZATION_FAILED model={} error={}", modelName, e.getMessage());
            throw new RuntimeException("Failed to serialize LLM request", e);
        }

        try {
            String raw = restClient.post()
                    .uri("/api/generate")
                    .body(requestBody)
                    .retrieve()
                    .body(String.class);

            if (raw == null || raw.isBlank()) {
                throw new RuntimeException("Empty response from LLM");
            }

            JsonNode node = MAPPER.readTree(raw);
            String response = node.path("response").asText();
            return stripFences(response);
        } catch (Exception e) {
            log.warn("LLM_CALL_FAILED model={} error={}", modelName, e.getMessage());
            throw new RuntimeException("LLM call failed: " + e.getMessage(), e);
        }
    }

    private String stripFences(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline != -1) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.lastIndexOf("```")).trim();
            }
        }
        return trimmed;
    }

    @Override
    public String providerName() {
        return "local";
    }

    @Override
    public String modelName() {
        return modelName;
    }

    private record OllamaRequest(String model, String prompt, boolean stream) {}
}
