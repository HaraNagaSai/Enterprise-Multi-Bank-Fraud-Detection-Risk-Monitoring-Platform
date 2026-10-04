package com.bank.frauddetection.controller;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

@RestController
@RequestMapping("/api/ml")
public class MlMonitoringController {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final RestTemplate restTemplate;
    private final String mlServiceUrl;
    private final HttpEntity<Void> requestEntity;

    public MlMonitoringController(
            @Value("${app.ml-service.url:http://localhost:8000}") String mlServiceUrl,
            @Value("${app.ml-service.api-key}") String apiKey,
            @Value("${app.ml-service.connect-timeout-ms:2000}") long connectTimeoutMs,
            @Value("${app.ml-service.read-timeout-ms:5000}") long readTimeoutMs
    ) {
        this.mlServiceUrl = trimTrailingSlash(mlServiceUrl);
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restTemplate = new RestTemplate(factory);
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-ML-API-Key", apiKey);
        this.requestEntity = new HttpEntity<>(headers);
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return getPublic("/health");
    }

    @GetMapping("/logs")
    public Map<String, Object> logs() {
        return getProtected("/logs?limit=100");
    }

    @GetMapping("/feature-importance")
    public Map<String, Object> featureImportance() {
        return getProtected("/model/feature-importance");
    }

    private Map<String, Object> getPublic(String path) {
        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                URI.create(mlServiceUrl + path),
                HttpMethod.GET,
                HttpEntity.EMPTY,
                MAP_RESPONSE_TYPE
        );
        return response.getBody() == null ? Map.of() : response.getBody();
    }

    private Map<String, Object> getProtected(String path) {
        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                URI.create(mlServiceUrl + path),
                HttpMethod.GET,
                requestEntity,
                MAP_RESPONSE_TYPE
        );
        return response.getBody() == null ? Map.of() : response.getBody();
    }

    private String trimTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            return "http://localhost:8000";
        }
        String normalized = value.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }
}
