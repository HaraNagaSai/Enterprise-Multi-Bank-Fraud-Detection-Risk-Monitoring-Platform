package com.bank.frauddetection.controller;

import com.bank.frauddetection.dto.feedback.FeedbackRequest;
import com.bank.frauddetection.dto.feedback.FeedbackResponse;
import com.bank.frauddetection.dto.feedback.FeedbackSummaryResponse;
import com.bank.frauddetection.service.FeedbackService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Gap 5 — Feedback Loop REST API (Layer 11).
 * Receives analyst verdicts to feed continuous learning pipeline.
 *
 * POST /api/feedback                         → submit analyst verdict
 * GET  /api/feedback/transaction/{id}        → get feedback for a transaction
 * GET  /api/feedback/case/{id}              → get feedback for a fraud case
 * GET  /api/feedback                         → paginated list
 * GET  /api/feedback/summary                 → verdict statistics
 */
@RestController
@RequestMapping("/api/feedback")
public class FeedbackController {

    private final FeedbackService feedbackService;

    public FeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @PostMapping
    public ResponseEntity<FeedbackResponse> submit(
            @Valid @RequestBody FeedbackRequest req,
            Principal principal) {
        FeedbackResponse response = feedbackService.submitFeedback(req, principal.getName());
        return ResponseEntity.status(201).body(response);
    }

    @GetMapping("/transaction/{transactionId}")
    public List<FeedbackResponse> byTransaction(
            @PathVariable Long transactionId,
            Principal principal) {
        return feedbackService.getByTransaction(transactionId, principal.getName());
    }

    @GetMapping("/case/{fraudCaseId}")
    public List<FeedbackResponse> byFraudCase(@PathVariable Long fraudCaseId) {
        return feedbackService.getByFraudCase(fraudCaseId);
    }

    @GetMapping
    public Page<FeedbackResponse> list(
            @RequestParam(required = false) Long bankId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return feedbackService.listRecent(bankId, page, size);
    }

    @GetMapping("/summary")
    public FeedbackSummaryResponse summary(
            @RequestParam(required = false) Long bankId,
            @RequestParam(defaultValue = "30") int days) {
        return feedbackService.summary(bankId, days);
    }
}
