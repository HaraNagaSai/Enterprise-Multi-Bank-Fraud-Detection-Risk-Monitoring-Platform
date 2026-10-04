package com.bank.frauddetection.agent.tools.chatbot;

import com.bank.frauddetection.agent.entity.AgentAssessment;
import com.bank.frauddetection.agent.repository.AgentAssessmentRepository;
import com.bank.frauddetection.agent.tools.ToolResult;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Retrieves the latest Risk Assessment Agent result for a given transaction.
 * Enforces bankId isolation using the stored bankId on the assessment.
 */
@Component
public class RiskAssessmentLookupTool {

    private static final Logger log = LoggerFactory.getLogger(RiskAssessmentLookupTool.class);

    private final AgentAssessmentRepository agentAssessmentRepository;

    public RiskAssessmentLookupTool(AgentAssessmentRepository agentAssessmentRepository) {
        this.agentAssessmentRepository = agentAssessmentRepository;
    }

    public ToolResult execute(ChatToolContext ctx) {
        if (ctx.transactionId() == null) {
            return ToolResult.failure("RiskAssessmentLookupTool", "No transactionId provided");
        }

        Optional<AgentAssessment> opt =
                agentAssessmentRepository.findTopByTransactionIdOrderByCreatedAtDesc(ctx.transactionId());
        if (opt.isEmpty()) {
            return ToolResult.success("RiskAssessmentLookupTool",
                    Map.of("status", "No risk assessment available for this transaction"));
        }

        AgentAssessment aa = opt.get();

        // Enforce tenant isolation
        if (ctx.bankId() != null && aa.getBankId() != null && !ctx.bankId().equals(aa.getBankId())) {
            log.warn("CHATBOT_TENANT_VIOLATION actor={} actorBank={} assessmentBank={}",
                    ctx.actorUsername(), ctx.bankId(), aa.getBankId());
            return ToolResult.failure("RiskAssessmentLookupTool", "Assessment not found");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("riskLevel", aa.getRiskLevel() != null ? aa.getRiskLevel().name() : "UNKNOWN");
        data.put("recommendedAction",
                aa.getRecommendedAction() != null ? aa.getRecommendedAction().name() : "UNKNOWN");
        data.put("confidence", aa.getConfidence() != null ? aa.getConfidence().toString() : "N/A");
        data.put("requiresHumanReview", aa.isRequiresHumanReview());
        data.put("reasonCodes", String.join(", ", aa.getReasonCodesList()));
        data.put("explanation", aa.getExplanation() != null ? aa.getExplanation() : "No explanation");
        data.put("evidence", String.join("; ", aa.getEvidenceList()));
        data.put("executionStatus", aa.getExecutionStatus().name());
        data.put("llmProvider", aa.getLlmProvider() != null ? aa.getLlmProvider() : "N/A");
        data.put("createdAt", aa.getCreatedAt().toString());

        return ToolResult.success("RiskAssessmentLookupTool", data);
    }
}
