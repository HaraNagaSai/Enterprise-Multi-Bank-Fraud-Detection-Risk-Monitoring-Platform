package com.bank.frauddetection.agent.controller;

import com.bank.frauddetection.agent.dto.AgentRiskAssessmentResponse;
import com.bank.frauddetection.agent.dto.AlertPrioritizationResponse;
import com.bank.frauddetection.agent.dto.PrioritizedAlertResponse;
import com.bank.frauddetection.agent.dto.TriggerAgentResponse;
import com.bank.frauddetection.agent.service.AlertPrioritizationAgentService;
import com.bank.frauddetection.agent.service.RiskAssessmentAgentService;
import com.bank.frauddetection.entity.User;
import com.bank.frauddetection.enums.RoleType;
import com.bank.frauddetection.repository.UserRepository;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final RiskAssessmentAgentService riskAssessmentAgentService;
    private final AlertPrioritizationAgentService alertPrioritizationAgentService;
    private final UserRepository userRepository;

    public AgentController(
            RiskAssessmentAgentService riskAssessmentAgentService,
            AlertPrioritizationAgentService alertPrioritizationAgentService,
            UserRepository userRepository
    ) {
        this.riskAssessmentAgentService = riskAssessmentAgentService;
        this.alertPrioritizationAgentService = alertPrioritizationAgentService;
        this.userRepository = userRepository;
    }

    /**
     * POST /api/agent/risk-assessment/{transactionId} — trigger risk assessment (202 Accepted)
     * Requires FRAUD_ANALYST, RISK_OFFICER, BANK_ADMIN, SUPER_ADMIN, or PLATFORM_ADMIN
     */
    @PostMapping("/risk-assessment/{transactionId}")
    public ResponseEntity<TriggerAgentResponse> triggerRiskAssessment(
            @PathVariable Long transactionId,
            Principal principal
    ) {
        Long bankId = resolveBankId(principal.getName());
        TriggerAgentResponse response = riskAssessmentAgentService.triggerManual(transactionId, bankId);
        return ResponseEntity.accepted().body(response);
    }

    /**
     * GET /api/agent/risk-assessment/{transactionId} — get latest risk assessment (200/404)
     * Requires FRAUD_ANALYST, RISK_OFFICER, BANK_ADMIN, SUPER_ADMIN, PLATFORM_ADMIN, or AUDITOR
     */
    @GetMapping("/risk-assessment/{transactionId}")
    public AgentRiskAssessmentResponse getRiskAssessment(
            @PathVariable Long transactionId,
            Principal principal
    ) {
        Long bankId = resolveBankId(principal.getName());
        return riskAssessmentAgentService.getLatestAssessment(transactionId, bankId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No assessment found for transaction " + transactionId));
    }

    /**
     * POST /api/agent/alerts/{alertId}/prioritize — trigger alert prioritization (202 Accepted)
     * Requires FRAUD_ANALYST, RISK_OFFICER, BANK_ADMIN, SUPER_ADMIN, or PLATFORM_ADMIN
     */
    @PostMapping("/alerts/{alertId}/prioritize")
    public ResponseEntity<TriggerAgentResponse> triggerPrioritization(
            @PathVariable Long alertId,
            Principal principal
    ) {
        Long bankId = resolveBankId(principal.getName());
        TriggerAgentResponse response = alertPrioritizationAgentService.triggerManual(alertId, bankId);
        return ResponseEntity.accepted().body(response);
    }

    /**
     * GET /api/agent/alerts/prioritized — returns all alerts sorted by priorityScore desc (200)
     * Requires FRAUD_ANALYST, RISK_OFFICER, BANK_ADMIN, SUPER_ADMIN, PLATFORM_ADMIN, or AUDITOR
     */
    @GetMapping("/alerts/prioritized")
    public List<PrioritizedAlertResponse> getPrioritizedAlerts(Principal principal) {
        Long bankId = resolveBankId(principal.getName());
        return alertPrioritizationAgentService.getPrioritizedAlerts(bankId);
    }

    private Long resolveBankId(String username) {
        return userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmail(username))
                .map(user -> {
                    // PLATFORM_ADMIN / SUPER_ADMIN have null bankId (see all banks)
                    boolean isPlatform = user.getRoles().stream()
                            .anyMatch(r -> r.getName() == RoleType.PLATFORM_ADMIN
                                    || r.getName() == RoleType.SUPER_ADMIN);
                    if (isPlatform) return null;
                    return user.getBank() == null ? null : user.getBank().getId();
                })
                .orElse(null);
    }
}
