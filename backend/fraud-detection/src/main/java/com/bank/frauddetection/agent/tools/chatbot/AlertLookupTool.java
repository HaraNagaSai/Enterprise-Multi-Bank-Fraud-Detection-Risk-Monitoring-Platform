package com.bank.frauddetection.agent.tools.chatbot;

import com.bank.frauddetection.agent.tools.ToolResult;
import com.bank.frauddetection.entity.Alert;
import com.bank.frauddetection.repository.AlertRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Retrieves alert data for the chatbot.
 * Enforces bankId isolation via the alert's associated transaction.
 */
@Component
public class AlertLookupTool {

    private static final Logger log = LoggerFactory.getLogger(AlertLookupTool.class);

    private final AlertRepository alertRepository;

    public AlertLookupTool(AlertRepository alertRepository) {
        this.alertRepository = alertRepository;
    }

    public ToolResult execute(ChatToolContext ctx) {
        if (ctx.alertId() == null) {
            return ToolResult.failure("AlertLookupTool", "No alertId provided");
        }

        Optional<Alert> opt = alertRepository.findById(ctx.alertId());
        if (opt.isEmpty()) {
            return ToolResult.failure("AlertLookupTool", "Alert not found");
        }

        Alert alert = opt.get();

        // Enforce tenant isolation via transaction's bank
        Long alertBankId = alert.getTransaction().getBank() != null
                ? alert.getTransaction().getBank().getId() : null;
        if (ctx.bankId() != null && !ctx.bankId().equals(alertBankId)) {
            log.warn("CHATBOT_TENANT_VIOLATION actor={} actorBank={} alertBank={}",
                    ctx.actorUsername(), ctx.bankId(), alertBankId);
            return ToolResult.failure("AlertLookupTool", "Alert not found");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("alertId", alert.getId());
        data.put("title", alert.getTitle());
        data.put("message", alert.getMessage());
        data.put("severity", alert.getSeverity().name());
        data.put("status", alert.getStatus().name());
        data.put("assignedTo", alert.getAssignedTo() != null ? alert.getAssignedTo() : "Unassigned");
        data.put("createdAt", alert.getCreatedAt().toString());
        data.put("transactionId", alert.getTransaction().getId());
        data.put("transactionReference", alert.getTransaction().getReference());

        if (alert.getFraudCase() != null) {
            data.put("fraudCaseId", alert.getFraudCase().getId());
            data.put("fraudCaseStatus", alert.getFraudCase().getStatus().name());
            data.put("fraudCaseRiskLevel", alert.getFraudCase().getRiskLevel().name());
            data.put("fraudCasePriority", alert.getFraudCase().getPriority().name());
        }

        return ToolResult.success("AlertLookupTool", data);
    }
}
