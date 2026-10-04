package com.bank.frauddetection.agent.service;

import com.bank.frauddetection.agent.dto.AlertPrioritizationResponse;
import com.bank.frauddetection.agent.dto.PrioritizedAlertResponse;
import com.bank.frauddetection.agent.dto.TriggerAgentResponse;
import com.bank.frauddetection.agent.entity.AlertPrioritizationResult;
import com.bank.frauddetection.agent.enums.AgentExecutionStatus;
import com.bank.frauddetection.agent.enums.AgentType;
import com.bank.frauddetection.agent.enums.AlertPriority;
import com.bank.frauddetection.agent.enums.RecommendedQueue;
import com.bank.frauddetection.agent.llm.LLMProvider;
import com.bank.frauddetection.agent.prompt.AlertPrioritizationPrompts;
import com.bank.frauddetection.agent.prompt.PromptBuilder;
import com.bank.frauddetection.agent.repository.AlertPrioritizationResultRepository;
import com.bank.frauddetection.agent.tools.AlertHistoryTool;
import com.bank.frauddetection.agent.tools.FraudCaseHistoryTool;
import com.bank.frauddetection.agent.tools.ToolContext;
import com.bank.frauddetection.agent.tools.ToolResult;
import com.bank.frauddetection.agent.tools.TransactionContextTool;
import com.bank.frauddetection.agent.validation.AgentOutputValidator;
import com.bank.frauddetection.agent.validation.InvalidAgentOutputException;
import com.bank.frauddetection.dto.alert.AlertResponse;
import com.bank.frauddetection.entity.Alert;
import com.bank.frauddetection.enums.AuditEventType;
import com.bank.frauddetection.enums.AuditStatus;
import com.bank.frauddetection.exception.BusinessException;
import com.bank.frauddetection.exception.ResourceNotFoundException;
import com.bank.frauddetection.repository.AlertRepository;
import com.bank.frauddetection.service.AuditService;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlertPrioritizationAgentService {

    private static final Logger log = LoggerFactory.getLogger(AlertPrioritizationAgentService.class);

    @Value("${agent.enabled:false}")
    private boolean agentEnabled;

    @Value("${agent.prompt.alert-prioritization-version:v1}")
    private String promptVersion;

    private final AlertRepository alertRepository;
    private final AlertPrioritizationResultRepository resultRepository;
    private final LLMProvider llmProvider;
    private final PromptBuilder promptBuilder;
    private final AgentOutputValidator validator;
    private final AuditService auditService;
    private final TransactionContextTool transactionContextTool;
    private final AlertHistoryTool alertHistoryTool;
    private final FraudCaseHistoryTool fraudCaseHistoryTool;

    public AlertPrioritizationAgentService(
            AlertRepository alertRepository,
            AlertPrioritizationResultRepository resultRepository,
            LLMProvider llmProvider,
            PromptBuilder promptBuilder,
            AgentOutputValidator validator,
            AuditService auditService,
            TransactionContextTool transactionContextTool,
            AlertHistoryTool alertHistoryTool,
            FraudCaseHistoryTool fraudCaseHistoryTool
    ) {
        this.alertRepository = alertRepository;
        this.resultRepository = resultRepository;
        this.llmProvider = llmProvider;
        this.promptBuilder = promptBuilder;
        this.validator = validator;
        this.auditService = auditService;
        this.transactionContextTool = transactionContextTool;
        this.alertHistoryTool = alertHistoryTool;
        this.fraudCaseHistoryTool = fraudCaseHistoryTool;
    }

    /**
     * Asynchronously execute alert prioritization. Never propagates exceptions.
     */
    @Async("agentTaskExecutor")
    public void prioritizeAsync(Long alertId, Long bankId) {
        log.info("AGENT_PRIORITIZATION_STARTED alertId={} bankId={}", alertId, bankId);
        AlertPrioritizationResult result = new AlertPrioritizationResult();
        result.setAlertId(alertId);
        result.setBankId(bankId);
        result.setAgentType(AgentType.ALERT_PRIORITIZATION);
        result.setLlmProvider(llmProvider.providerName());
        result.setModelName(llmProvider.modelName());
        result.setPromptVersion(promptVersion);

        try {
            if (!agentEnabled) {
                log.info("AGENT_DISABLED alertId={}", alertId);
                persistFailure(result, AgentExecutionStatus.AGENT_DISABLED,
                        AlertPriority.MEDIUM, 50, RecommendedQueue.STANDARD_REVIEW,
                        "AGENT_DISABLED", "Agent is disabled by configuration.");
                return;
            }

            Alert alert = alertRepository.findById(alertId).orElse(null);
            if (alert == null) {
                log.warn("AGENT_ALERT_NOT_FOUND alertId={}", alertId);
                persistFailure(result, AgentExecutionStatus.AGENT_UNAVAILABLE,
                        AlertPriority.MEDIUM, 50, RecommendedQueue.STANDARD_REVIEW,
                        "ALERT_NOT_FOUND", "Alert not found: " + alertId);
                return;
            }

            // enforce tenant isolation
            Long alertBankId = alert.getTransaction().getBank() == null ? null : alert.getTransaction().getBank().getId();
            if (bankId != null && alertBankId != null && !bankId.equals(alertBankId)) {
                log.warn("AGENT_CROSS_TENANT_ACCESS_DENIED alertId={} ctxBankId={} alertBankId={}",
                        alertId, bankId, alertBankId);
                persistFailure(result, AgentExecutionStatus.AGENT_UNAVAILABLE,
                        AlertPriority.MEDIUM, 50, RecommendedQueue.STANDARD_REVIEW,
                        "CROSS_TENANT_DENIED", "Cross-tenant access denied.");
                auditService.log(AuditEventType.AGENT_PRIORITIZATION_FAILED, null, null, bankId,
                        "Cross-tenant access attempt on agent prioritization for alert " + alertId,
                        AuditStatus.FAILURE);
                return;
            }

            Long transactionId = alert.getTransaction().getId();
            ToolContext ctx = ToolContext.of(bankId,
                    alert.getTransaction().getBranch() == null ? null : alert.getTransaction().getBranch().getId(),
                    transactionId, null);

            // Collect signals as tool results
            List<ToolResult> toolResults = new ArrayList<>();
            toolResults.add(transactionContextTool.execute(ctx));
            toolResults.add(alertHistoryTool.execute(ctx));
            toolResults.add(fraudCaseHistoryTool.execute(ctx));

            // Add alert-specific signals
            Map<String, Object> alertSignals = new HashMap<>();
            alertSignals.put("alertId", alertId);
            alertSignals.put("severity", alert.getSeverity().name());
            alertSignals.put("status", alert.getStatus().name());
            alertSignals.put("alertAge_hours",
                    (System.currentTimeMillis() - alert.getCreatedAt().toEpochMilli()) / 3600000L);
            toolResults.add(ToolResult.success("AlertSignalsTool", alertSignals));

            String systemPrompt = AlertPrioritizationPrompts.systemPrompt(promptVersion);
            String userPrompt = promptBuilder.build(toolResults);

            String rawOutput;
            try {
                rawOutput = llmProvider.complete(systemPrompt, userPrompt);
            } catch (Exception e) {
                log.warn("AGENT_LLM_FAILURE alertId={} error={}", alertId, e.getMessage());
                persistFailure(result, AgentExecutionStatus.LLM_FAILURE,
                        AlertPriority.MEDIUM, 50, RecommendedQueue.STANDARD_REVIEW,
                        "LLM_FAILURE", "LLM call failed: " + e.getMessage());
                auditService.log(AuditEventType.AGENT_PRIORITIZATION_FAILED, null, null, bankId,
                        "Agent prioritization LLM failure for alert " + alertId, AuditStatus.FAILURE);
                return;
            }

            JsonNode validated;
            try {
                validated = validator.validatePrioritization(rawOutput);
            } catch (InvalidAgentOutputException e) {
                log.warn("AGENT_INVALID_OUTPUT alertId={} error={}", alertId, e.getMessage());
                persistFailure(result, AgentExecutionStatus.INVALID_OUTPUT,
                        AlertPriority.MEDIUM, 50, RecommendedQueue.STANDARD_REVIEW,
                        "INVALID_OUTPUT", "Invalid LLM output: " + e.getMessage());
                auditService.log(AuditEventType.AGENT_PRIORITIZATION_FAILED, null, null, bankId,
                        "Agent prioritization invalid output for alert " + alertId, AuditStatus.FAILURE);
                return;
            }

            result.setPriority(AlertPriority.valueOf(validated.get("priority").asText()));
            result.setPriorityScore(validated.get("priorityScore").asInt());
            result.setRecommendedQueue(RecommendedQueue.valueOf(validated.get("recommendedQueue").asText()));
            result.setReasonCodes(buildCsv(validated.get("reasonCodes")));
            result.setExplanation(validated.get("explanation").asText());
            result.setExecutionStatus(AgentExecutionStatus.COMPLETED);

            resultRepository.save(result);
            log.info("AGENT_PRIORITIZATION_COMPLETED alertId={} priority={} score={} queue=COMPLETED",
                    alertId, result.getPriority(), result.getPriorityScore());
            auditService.log(AuditEventType.AGENT_PRIORITIZATION_COMPLETED, null, null, bankId,
                    "Agent prioritization completed for alert " + alertId
                    + " priority=" + result.getPriority()
                    + " score=" + result.getPriorityScore(),
                    AuditStatus.SUCCESS);

        } catch (Exception e) {
            log.error("AGENT_PRIORITIZATION_UNEXPECTED_FAILURE alertId={} error={}", alertId, e.getMessage(), e);
            try {
                persistFailure(result, AgentExecutionStatus.AGENT_UNAVAILABLE,
                        AlertPriority.MEDIUM, 50, RecommendedQueue.STANDARD_REVIEW,
                        "UNEXPECTED_FAILURE", e.getMessage());
                auditService.log(AuditEventType.AGENT_PRIORITIZATION_FAILED, null, null, bankId,
                        "Agent prioritization unexpected failure for alert " + alertId, AuditStatus.FAILURE);
            } catch (Exception inner) {
                log.error("AGENT_PERSIST_FAILURE alertId={} error={}", alertId, inner.getMessage());
            }
        }
    }

    /**
     * Manually trigger prioritization for a given alert.
     */
    @Transactional(readOnly = true)
    public TriggerAgentResponse triggerManual(Long alertId, Long actorBankId) {
        Alert alert = alertRepository.findById(alertId)
                .orElseThrow(() -> new ResourceNotFoundException("Alert not found: " + alertId));
        Long alertBankId = alert.getTransaction().getBank() == null ? null : alert.getTransaction().getBank().getId();
        if (actorBankId != null && alertBankId != null && !actorBankId.equals(alertBankId)) {
            throw new BusinessException("Cannot access another bank's alert");
        }
        prioritizeAsync(alertId, alertBankId);
        return TriggerAgentResponse.accepted("Alert prioritization triggered", alertId);
    }

    /**
     * Returns alerts sorted by priorityScore descending; alerts with no result appear at bottom sorted by severity.
     */
    @Transactional(readOnly = true)
    public List<PrioritizedAlertResponse> getPrioritizedAlerts(Long actorBankId) {
        // get all alerts visible to this actor
        List<com.bank.frauddetection.entity.Alert> alerts = alertRepository.search(null, actorBankId, null);

        return alerts.stream().map(alert -> {
            Optional<AlertPrioritizationResult> latest = resultRepository.findTopByAlertIdOrderByCreatedAtDesc(alert.getId())
                    .filter(r -> actorBankId == null || r.getBankId() == null || actorBankId.equals(r.getBankId()));
            AlertPrioritizationResponse priResponse = latest.map(AlertPrioritizationResponse::fromEntity).orElse(null);
            return new PrioritizedAlertResponse(toAlertResponse(alert), priResponse);
        })
        .sorted(Comparator.comparingInt((PrioritizedAlertResponse par) -> {
            if (par.prioritization() != null && par.prioritization().executionStatus() == AgentExecutionStatus.COMPLETED) {
                return -par.prioritization().priorityScore(); // negate for descending
            }
            // fallback: severity score
            return -severityScore(par.alert().severity());
        }))
        .toList();
    }

    public Optional<AlertPrioritizationResponse> getLatestPrioritization(Long alertId, Long actorBankId) {
        return resultRepository.findTopByAlertIdOrderByCreatedAtDesc(alertId)
                .filter(r -> actorBankId == null || r.getBankId() == null || actorBankId.equals(r.getBankId()))
                .map(AlertPrioritizationResponse::fromEntity);
    }

    /** Inline conversion to avoid circular dependency with AlertService. */
    private AlertResponse toAlertResponse(Alert alert) {
        return new AlertResponse(
                alert.getId(),
                alert.getFraudCase() != null ? alert.getFraudCase().getId() : null,
                alert.getTransaction().getId(),
                alert.getTransaction().getReference(),
                alert.getTitle(),
                alert.getMessage(),
                alert.getSeverity(),
                alert.getStatus(),
                alert.getAssignedTo(),
                alert.getCreatedAt(),
                alert.getResolvedAt()
        );
    }

    private int severityScore(com.bank.frauddetection.enums.RiskLevel severity) {
        return switch (severity) {
            case CRITICAL -> 4;
            case HIGH -> 3;
            case MEDIUM -> 2;
            case LOW -> 1;
        };
    }

    private void persistFailure(AlertPrioritizationResult result, AgentExecutionStatus status,
                                AlertPriority priority, int score, RecommendedQueue queue,
                                String reasonCode, String explanation) {
        result.setExecutionStatus(status);
        result.setPriority(priority);
        result.setPriorityScore(score);
        result.setRecommendedQueue(queue);
        result.setReasonCodes(reasonCode);
        result.setExplanation(explanation);
        resultRepository.save(result);
    }

    private String buildCsv(JsonNode arrayNode) {
        if (arrayNode == null || !arrayNode.isArray()) return "";
        List<String> items = new ArrayList<>();
        arrayNode.forEach(n -> items.add(n.asText()));
        return String.join(", ", items);
    }
}
