package com.bank.frauddetection.agent.llm;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LLMProviderFactory {

    private static final Logger log = LoggerFactory.getLogger(LLMProviderFactory.class);

    @Value("${agent.llm.provider:stub}")
    private String provider;

    @Value("${agent.llm.model-name:llama3.2}")
    private String modelName;

    @Value("${agent.llm.base-url:http://localhost:11434}")
    private String baseUrl;

    @Value("${agent.llm.timeout-ms:30000}")
    private long timeoutMs;

    @Bean
    public LLMProvider llmProvider() {
        if ("local".equalsIgnoreCase(provider)) {
            log.info("LLM_PROVIDER_SELECTED provider=local model={} baseUrl={}", modelName, baseUrl);
            return new LocalLLMProvider(baseUrl, modelName, timeoutMs);
        }
        log.info("LLM_PROVIDER_SELECTED provider=stub");
        return new StubLLMProvider();
    }
}
