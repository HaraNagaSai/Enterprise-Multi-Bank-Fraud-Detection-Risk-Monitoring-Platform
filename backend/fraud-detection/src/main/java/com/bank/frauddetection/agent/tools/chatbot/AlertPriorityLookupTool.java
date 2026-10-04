package com.bank.frauddetection.agent.tools.chatbot;

import com.bank.frauddetection.agent.entity.AlertPrioritizationResult;
import com.bank.frauddetection.agent.repository.AlertPrioritizationResultRepository;
import com.bank.frauddetection.agent.tools.ToolResult;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Retrieves the latest Alert Prioritization Agent result for a given alert.
 * Enforces bankId isolation using the stored bankId on the result.
 */
@Component
public class AlertPriorityLookupTool {

    private static final Logger log = LoggerFactory.getLogger(AlertPriorityLookupTool.class);

    private final AlertPrioritizationResultRepository resultRepository;

    public AlertPriorityLookupTool(AlertPrioritizationResultRepository resultRepository) {
        this.resultRepository = resultRepository;
    }

    public ToolResult execute(ChatToolContext ctx) {
        if (ctx.alertId() == null) {
            return ToolResult.failure("AlertPriorityLookupTool", "No alertId provided");
        }

        Optional<AlertPrioritizationResult> opt =
                resultRepository.findTopByAlertIdOrderByCreatedAtDesc(ctx.alertId());
        if (opt.isEmpty()) {
            return ToolResult.success("AlertPriorityLookupTool",
                    Map.of("status", "No prioritization result available for this alert"));
        }

        AlertPrioritizationResult result = opt.get();

        // Enforce tenant isolation
        if (ctx.bankId() != null && result.getBankId() != null
                && !ctx.bankId().equals(result.getBankId())) {
            log.warn("CHATBOT_TENANT_VIOLATION actor={} actorBank={} resultBank={}",
                    ctx.actorUsername(), ctx.bankId(), result.getBankId());
            return ToolResult.failure("AlertPriorityLookupTool", "Prioritization result not found");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("priority", result.getPriority().name());
        data.put("priorityScore", result.getPriorityScore());
        data.put("recommendedQueue", result.getRecommendedQueue().name());
        data.put("reasonCodes", String.join(", ", result.getReasonCodesList()));
        data.put("explanation", result.getExplanation() != null ? result.getExplanation() : "No explanation");
        data.put("executionStatus", result.getExecutionStatus().name());
        data.put("llmProvider", result.getLlmProvider() != null ? result.getLlmProvider() : "N/A");
        data.put("createdAt", result.getCreatedAt().toString());

        return ToolResult.success("AlertPriorityLookupTool", data);
    }
}
