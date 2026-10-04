package com.bank.frauddetection.agent.service;

import com.bank.frauddetection.agent.dto.AgentRiskAssessmentResponse;
import com.bank.frauddetection.agent.dto.TriggerAgentResponse;
import com.bank.frauddetection.agent.entity.AgentAssessment;
import com.bank.frauddetection.agent.enums.AgentExecutionStatus;
import com.bank.frauddetection.agent.enums.AgentRecommendedAction;
import com.bank.frauddetection.agent.enums.AgentType;
import com.bank.frauddetection.agent.llm.LLMProvider;
import com.bank.frauddetection.agent.prompt.PromptBuilder;
import com.bank.frauddetection.agent.prompt.RiskAssessmentPrompts;
import com.bank.frauddetection.agent.repository.AgentAssessmentRepository;
import com.bank.frauddetection.agent.tools.AlertHistoryTool;
import com.bank.frauddetection.agent.tools.BeneficiaryContextTool;
import com.bank.frauddetection.agent.tools.CustomerRiskContextTool;
import com.bank.frauddetection.agent.tools.DeviceRiskTool;
import com.bank.frauddetection.agent.tools.FraudCaseHistoryTool;
import com.bank.frauddetection.agent.tools.ToolContext;
import com.bank.frauddetection.agent.tools.ToolResult;
import com.bank.frauddetection.agent.tools.TransactionContextTool;
import com.bank.frauddetection.agent.tools.TransactionHistoryTool;
import com.bank.frauddetection.agent.validation.AgentOutputValidator;
import com.bank.frauddetection.agent.validation.InvalidAgentOutputException;
import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.enums.AuditEventType;
import com.bank.frauddetection.enums.AuditStatus;
import com.bank.frauddetection.enums.RiskLevel;
import com.bank.frauddetection.exception.BusinessException;
import com.bank.frauddetection.exception.ResourceNotFoundException;
import com.bank.frauddetection.repository.TransactionRepository;
import com.bank.frauddetection.service.AuditService;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiskAssessmentAgentService {

    private static final Logger log = LoggerFactory.getLogger(RiskAssessmentAgentService.class);

    @Value("${agent.enabled:false}")
    private boolean agentEnabled;

    @Value("${agent.prompt.risk-assessment-version:v1}")
    private String promptVersion;

    private final TransactionRepository transactionRepository;
    private final AgentAssessmentRepository agentAssessmentRepository;
    private final LLMProvider llmProvider;
    private final PromptBuilder promptBuilder;
    private final AgentOutputValidator validator;
    private final AuditService auditService;

    private final TransactionContextTool transactionContextTool;
    private final CustomerRiskContextTool customerRiskContextTool;
    private final BeneficiaryContextTool beneficiaryContextTool;
    private final DeviceRiskTool deviceRiskTool;
    private final AlertHistoryTool alertHistoryTool;
    private final FraudCaseHistoryTool fraudCaseHistoryTool;
    private final TransactionHistoryTool transactionHistoryTool;

    public RiskAssessmentAgentService(
            TransactionRepository transactionRepository,
            AgentAssessmentRepository agentAssessmentRepository,
            LLMProvider llmProvider,
            PromptBuilder promptBuilder,
            AgentOutputValidator validator,
            AuditService auditService,
            TransactionContextTool transactionContextTool,
            CustomerRiskContextTool customerRiskContextTool,
            BeneficiaryContextTool beneficiaryContextTool,
            DeviceRiskTool deviceRiskTool,
            AlertHistoryTool alertHistoryTool,
            FraudCaseHistoryTool fraudCaseHistoryTool,
            TransactionHistoryTool transactionHistoryTool
    ) {
        this.transactionRepository = transactionRepository;
        this.agentAssessmentRepository = agentAssessmentRepository;
        this.llmProvider = llmProvider;
        this.promptBuilder = promptBuilder;
        this.validator = validator;
        this.auditService = auditService;
        this.transactionContextTool = transactionContextTool;
        this.customerRiskContextTool = customerRiskContextTool;
        this.beneficiaryContextTool = beneficiaryContextTool;
        this.deviceRiskTool = deviceRiskTool;
        this.alertHistoryTool = alertHistoryTool;
        this.fraudCaseHistoryTool = fraudCaseHistoryTool;
        this.transactionHistoryTool = transactionHistoryTool;
    }

    /**
     * Asynchronously execute the risk assessment agent for a given transaction.
     * Never propagates exceptions to the caller — all failures are persisted as failure records.
     */
    @Async("agentTaskExecutor")
    public void assessAsync(Long transactionId, Long bankId) {
        log.info("AGENT_RISK_ASSESSMENT_STARTED transactionId={} bankId={}", transactionId, bankId);
        AgentAssessment assessment = new AgentAssessment();
        assessment.setTransactionId(transactionId);
        assessment.setBankId(bankId);
        assessment.setAgentType(AgentType.RISK_ASSESSMENT);
        assessment.setLlmProvider(llmProvider.providerName());
        assessment.setModelName(llmProvider.modelName());
        assessment.setPromptVersion(promptVersion);

        try {
            // GOAL: check agent enabled
            if (!agentEnabled) {
                log.info("AGENT_DISABLED transactionId={}", transactionId);
                persistFailure(assessment, AgentExecutionStatus.AGENT_DISABLED,
                        RiskLevel.MEDIUM, AgentRecommendedAction.REVIEW,
                        "AGENT_DISABLED", "Agent is disabled by configuration.");
                return;
            }

            // OBSERVE: verify transaction exists and belongs to correct bank
            Transaction tx = transactionRepository.findById(transactionId).orElse(null);
            if (tx == null) {
                log.warn("AGENT_TRANSACTION_NOT_FOUND transactionId={}", transactionId);
                persistFailure(assessment, AgentExecutionStatus.AGENT_UNAVAILABLE,
                        RiskLevel.MEDIUM, AgentRecommendedAction.REVIEW,
                        "TRANSACTION_NOT_FOUND", "Transaction not found: " + transactionId);
                return;
            }
            if (bankId != null && tx.getBank() != null && !bankId.equals(tx.getBank().getId())) {
                log.warn("AGENT_CROSS_TENANT_ACCESS_DENIED transactionId={} ctxBankId={} txBankId={}",
                        transactionId, bankId, tx.getBank().getId());
                persistFailure(assessment, AgentExecutionStatus.AGENT_UNAVAILABLE,
                        RiskLevel.MEDIUM, AgentRecommendedAction.REVIEW,
                        "CROSS_TENANT_DENIED", "Cross-tenant access denied.");
                auditService.log(AuditEventType.AGENT_ASSESSMENT_FAILED, null, null, bankId,
                        "Cross-tenant access attempt on agent assessment for transaction " + transactionId,
                        AuditStatus.FAILURE);
                return;
            }

            ToolContext ctx = ToolContext.of(bankId, tx.getBranch() == null ? null : tx.getBranch().getId(),
                    transactionId, null);

            // RETRIEVE: collect evidence from all tools
            List<ToolResult> toolResults = new ArrayList<>();
            toolResults.add(transactionContextTool.execute(ctx));
            toolResults.add(customerRiskContextTool.execute(ctx));
            toolResults.add(beneficiaryContextTool.execute(ctx));
            toolResults.add(deviceRiskTool.execute(ctx));
            toolResults.add(alertHistoryTool.execute(ctx));
            toolResults.add(fraudCaseHistoryTool.execute(ctx));
            toolResults.add(transactionHistoryTool.execute(ctx));

            // REASON: build prompts and call LLM
            String systemPrompt = RiskAssessmentPrompts.systemPrompt(promptVersion);
            String userPrompt = promptBuilder.build(toolResults);

            String rawOutput;
            try {
                rawOutput = llmProvider.complete(systemPrompt, userPrompt);
            } catch (Exception e) {
                log.warn("AGENT_LLM_FAILURE transactionId={} error={}", transactionId, e.getMessage());
                persistFailure(assessment, AgentExecutionStatus.LLM_FAILURE,
                        RiskLevel.MEDIUM, AgentRecommendedAction.REVIEW,
                        "LLM_FAILURE", "LLM call failed: " + e.getMessage());
                auditService.log(AuditEventType.AGENT_ASSESSMENT_FAILED, null, null, bankId,
                        "Agent assessment LLM failure for transaction " + transactionId, AuditStatus.FAILURE);
                return;
            }

            // EVALUATE: validate output
            JsonNode validated;
            try {
                validated = validator.validateRiskAssessment(rawOutput);
            } catch (InvalidAgentOutputException e) {
                log.warn("AGENT_INVALID_OUTPUT transactionId={} error={}", transactionId, e.getMessage());
                persistFailure(assessment, AgentExecutionStatus.INVALID_OUTPUT,
                        RiskLevel.MEDIUM, AgentRecommendedAction.REVIEW,
                        "INVALID_OUTPUT", "Invalid LLM output: " + e.getMessage());
                auditService.log(AuditEventType.AGENT_ASSESSMENT_FAILED, null, null, bankId,
                        "Agent assessment invalid output for transaction " + transactionId, AuditStatus.FAILURE);
                return;
            }

            // PRODUCE: map to entity
            assessment.setRiskLevel(RiskLevel.valueOf(validated.get("riskLevel").asText()));
            assessment.setRecommendedAction(AgentRecommendedAction.valueOf(validated.get("recommendedAction").asText()));
            assessment.setConfidence(BigDecimal.valueOf(validated.get("confidence").asDouble()));
            assessment.setReasonCodes(buildCsv(validated.get("reasonCodes")));
            assessment.setExplanation(validated.get("explanation").asText());
            assessment.setRequiresHumanReview(validated.get("requiresHumanReview").asBoolean(true));
            JsonNode evidenceNode = validated.path("evidence");
            if (!evidenceNode.isMissingNode() && evidenceNode.isArray()) {
                assessment.setEvidence(buildCsv(evidenceNode));
            }
            assessment.setExecutionStatus(AgentExecutionStatus.COMPLETED);

            // VALIDATE & persist
            agentAssessmentRepository.save(assessment);
            log.info("AGENT_RISK_ASSESSMENT_COMPLETED transactionId={} riskLevel={} action={} status=COMPLETED",
                    transactionId, assessment.getRiskLevel(), assessment.getRecommendedAction());
            auditService.log(AuditEventType.AGENT_ASSESSMENT_COMPLETED, null, null, bankId,
                    "Agent assessment completed for transaction " + transactionId
                    + " riskLevel=" + assessment.getRiskLevel()
                    + " action=" + assessment.getRecommendedAction(),
                    AuditStatus.SUCCESS);

        } catch (Exception e) {
            log.error("AGENT_RISK_ASSESSMENT_UNEXPECTED_FAILURE transactionId={} error={}", transactionId, e.getMessage(), e);
            try {
                persistFailure(assessment, AgentExecutionStatus.AGENT_UNAVAILABLE,
                        RiskLevel.MEDIUM, AgentRecommendedAction.REVIEW,
                        "UNEXPECTED_FAILURE", e.getMessage());
                auditService.log(AuditEventType.AGENT_ASSESSMENT_FAILED, null, null, bankId,
                        "Agent assessment unexpected failure for transaction " + transactionId, AuditStatus.FAILURE);
            } catch (Exception inner) {
                log.error("AGENT_PERSIST_FAILURE transactionId={} error={}", transactionId, inner.getMessage());
            }
        }
    }

    /**
     * Manually trigger agent assessment — validates RBAC and bank ownership.
     */
    @Transactional(readOnly = true)
    public TriggerAgentResponse triggerManual(Long transactionId, Long actorBankId) {
        Transaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));
        if (actorBankId != null && tx.getBank() != null && !actorBankId.equals(tx.getBank().getId())) {
            throw new BusinessException("Cannot access another bank's transaction");
        }
        Long bankId = tx.getBank() == null ? null : tx.getBank().getId();
        auditService.log(AuditEventType.AGENT_ASSESSMENT_REQUESTED, null, null, bankId,
                "Agent assessment manually triggered for transaction " + transactionId, AuditStatus.SUCCESS);
        assessAsync(transactionId, bankId);
        return TriggerAgentResponse.accepted("Risk assessment triggered", transactionId);
    }

    public Optional<AgentRiskAssessmentResponse> getLatestAssessment(Long transactionId, Long actorBankId) {
        return agentAssessmentRepository.findTopByTransactionIdOrderByCreatedAtDesc(transactionId)
                .filter(a -> actorBankId == null || a.getBankId() == null || actorBankId.equals(a.getBankId()))
                .map(AgentRiskAssessmentResponse::fromEntity);
    }

    private void persistFailure(AgentAssessment assessment, AgentExecutionStatus status,
                                RiskLevel riskLevel, AgentRecommendedAction action,
                                String reasonCode, String explanation) {
        assessment.setExecutionStatus(status);
        assessment.setRiskLevel(riskLevel);
        assessment.setRecommendedAction(action);
        assessment.setReasonCodes(reasonCode);
        assessment.setExplanation(explanation);
        assessment.setRequiresHumanReview(true);
        agentAssessmentRepository.save(assessment);
    }

    private String buildCsv(JsonNode arrayNode) {
        if (arrayNode == null || !arrayNode.isArray()) return "";
        List<String> items = new ArrayList<>();
        arrayNode.forEach(n -> items.add(n.asText()));
        return String.join(", ", items);
    }
}
