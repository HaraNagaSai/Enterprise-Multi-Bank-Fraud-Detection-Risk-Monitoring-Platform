package com.bank.frauddetection.agent.controller;

import com.bank.frauddetection.agent.service.FraudAssistantService;
import com.bank.frauddetection.dto.assistant.ChatRequest;
import com.bank.frauddetection.dto.assistant.ChatResponse;
import com.bank.frauddetection.entity.User;
import com.bank.frauddetection.enums.RoleType;
import com.bank.frauddetection.repository.UserRepository;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for the Fraud Investigation Assistant chatbot.
 *
 * POST /api/fraud-assistant/chat
 *
 * Allowed roles: FRAUD_ANALYST, RISK_OFFICER, AUDITOR, BANK_ADMIN, SUPER_ADMIN, PLATFORM_ADMIN
 *
 * bankId is ALWAYS resolved from the authenticated Principal — never trusted from the request body.
 */
@RestController
@RequestMapping("/api/fraud-assistant")
public class FraudAssistantController {

    private final FraudAssistantService fraudAssistantService;
    private final UserRepository userRepository;

    public FraudAssistantController(
            FraudAssistantService fraudAssistantService,
            UserRepository userRepository
    ) {
        this.fraudAssistantService = fraudAssistantService;
        this.userRepository = userRepository;
    }

    /**
     * Submit a fraud investigation question to the assistant.
     *
     * @param request  The chat message plus optional context IDs (transactionId, alertId, fraudCaseId).
     * @param principal The authenticated user — used to derive bankId.
     * @return Structured ChatResponse with answer, confidence, sources, requiresHumanReview.
     */
    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(
            @Valid @RequestBody ChatRequest request,
            Principal principal
    ) {
        Long bankId = resolveBankId(principal.getName());
        ChatResponse response = fraudAssistantService.chat(request, principal.getName(), bankId);
        return ResponseEntity.ok(response);
    }

    /**
     * Resolves the bankId from the authenticated user.
     * PLATFORM_ADMIN and SUPER_ADMIN get null bankId (can see all banks).
     * All other users are scoped to their assigned bank.
     * Same pattern as AgentController.resolveBankId().
     */
    private Long resolveBankId(String username) {
        return userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmail(username))
                .map(user -> {
                    boolean isPlatform = user.getRoles().stream()
                            .anyMatch(r -> r.getName() == RoleType.PLATFORM_ADMIN
                                    || r.getName() == RoleType.SUPER_ADMIN);
                    if (isPlatform) return null;
                    return user.getBank() == null ? null : user.getBank().getId();
                })
                .orElse(null);
    }
}
