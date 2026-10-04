package com.bank.frauddetection.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bank.frauddetection.entity.Transaction;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class MlServiceClientTest {

    @Test
    void sendsApiKeyAndReadsProbabilityOverHttp() throws Exception {
        String apiKey = "test-ml-api-key-that-is-at-least-32-chars";
        AtomicReference<String> receivedApiKey = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/predict", exchange -> {
            receivedApiKey.set(exchange.getRequestHeaders().getFirst("X-ML-API-Key"));
            exchange.getRequestBody().readAllBytes();
            byte[] response = "{\"fraudProbability\":0.42,\"mlRiskScore\":42}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();

        try {
            MlServiceClient client = new MlServiceClient(
                    "http://127.0.0.1:" + server.getAddress().getPort(),
                    true,
                    apiKey,
                    1_000,
                    1_000
            );
            Transaction transaction = new Transaction();
            transaction.setAmount(new BigDecimal("1000.00"));
            transaction.setTransactionType("TRANSFER");

            assertEquals(0.42, client.predictFraudProbability(transaction), 0.000001);
            assertEquals(apiKey, receivedApiKey.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void enabledClientRejectsWeakApiKey() {
        assertThrows(IllegalArgumentException.class, () -> new MlServiceClient(
                "http://127.0.0.1:8000",
                true,
                "too-short",
                1_000,
                1_000
        ));
    }
}
