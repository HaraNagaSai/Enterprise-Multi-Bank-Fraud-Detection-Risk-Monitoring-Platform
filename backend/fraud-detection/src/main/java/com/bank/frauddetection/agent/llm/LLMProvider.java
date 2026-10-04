package com.bank.frauddetection.agent.llm;

public interface LLMProvider {

    /**
     * Calls the LLM with the given system and user prompts and returns the raw text response.
     */
    String complete(String systemPrompt, String userPrompt);

    default String providerName() {
        return "unknown";
    }

    default String modelName() {
        return "unknown";
    }
}
