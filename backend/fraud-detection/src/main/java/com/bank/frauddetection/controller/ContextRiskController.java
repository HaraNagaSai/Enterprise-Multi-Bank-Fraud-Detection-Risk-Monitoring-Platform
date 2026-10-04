package com.bank.frauddetection.controller;

import com.bank.frauddetection.dto.context.ContextRiskResponse;
import com.bank.frauddetection.service.ContextRiskAnalysisService;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Layer 5 — Context Risk Analysis REST API.
 * Exposes the pre-computed context analysis for a transaction.
 *
 * GET /api/context-risk/{transactionId} → latest context risk result
 */
@RestController
@RequestMapping("/api/context-risk")
public class ContextRiskController {

    private final ContextRiskAnalysisService contextRiskAnalysisService;

    public ContextRiskController(ContextRiskAnalysisService contextRiskAnalysisService) {
        this.contextRiskAnalysisService = contextRiskAnalysisService;
    }

    @GetMapping("/{transactionId}")
    public ResponseEntity<ContextRiskResponse> getLatest(@PathVariable Long transactionId) {
        Optional<ContextRiskResponse> result = contextRiskAnalysisService.getLatest(transactionId);
        return result.map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
