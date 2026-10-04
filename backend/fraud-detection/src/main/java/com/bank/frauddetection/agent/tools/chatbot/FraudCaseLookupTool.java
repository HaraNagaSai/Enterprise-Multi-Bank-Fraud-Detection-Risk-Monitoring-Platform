package com.bank.frauddetection.agent.tools.chatbot;

import com.bank.frauddetection.agent.tools.ToolResult;
import com.bank.frauddetection.entity.FraudCase;
import com.bank.frauddetection.repository.FraudCaseRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Retrieves fraud case data for the chatbot.
 * Enforces bankId isolation via the case's transaction.
 */
@Component
public class FraudCaseLookupTool {

    private static final Logger log = LoggerFactory.getLogger(FraudCaseLookupTool.class);

    private final FraudCaseRepository fraudCaseRepository;

    public FraudCaseLookupTool(FraudCaseRepository fraudCaseRepository) {
        this.fraudCaseRepository = fraudCaseRepository;
    }

    public ToolResult execute(ChatToolContext ctx) {
        if (ctx.fraudCaseId() == null) {
            return ToolResult.failure("FraudCaseLookupTool", "No fraudCaseId provided");
        }

        Optional<FraudCase> opt = fraudCaseRepository.findById(ctx.fraudCaseId());
        if (opt.isEmpty()) {
            return ToolResult.failure("FraudCaseLookupTool", "Fraud case not found");
        }

        FraudCase fc = opt.get();

        // Enforce tenant isolation via transaction's bank
        Long caseBankId = fc.getTransaction().getBank() != null
                ? fc.getTransaction().getBank().getId() : null;
        if (ctx.bankId() != null && !ctx.bankId().equals(caseBankId)) {
            log.warn("CHATBOT_TENANT_VIOLATION actor={} actorBank={} caseBank={}",
                    ctx.actorUsername(), ctx.bankId(), caseBankId);
            return ToolResult.failure("FraudCaseLookupTool", "Fraud case not found");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fraudCaseId", fc.getId());
        data.put("transactionId", fc.getTransaction().getId());
        data.put("transactionReference", fc.getTransaction().getReference());
        data.put("riskScore", fc.getRiskScore());
        data.put("riskLevel", fc.getRiskLevel().name());
        data.put("decision", fc.getDecision().name());
        data.put("status", fc.getStatus().name());
        data.put("priority", fc.getPriority().name());
        data.put("reason", fc.getReason());
        data.put("investigationNotes",
                fc.getInvestigationNotes() != null ? fc.getInvestigationNotes() : "No notes yet");
        data.put("reviewedBy", fc.getReviewedBy() != null ? fc.getReviewedBy() : "Not reviewed");
        data.put("assignedTo",
                fc.getAssignedTo() != null ? fc.getAssignedTo().getUsername() : "Unassigned");
        data.put("createdAt", fc.getCreatedAt().toString());

        return ToolResult.success("FraudCaseLookupTool", data);
    }
}
