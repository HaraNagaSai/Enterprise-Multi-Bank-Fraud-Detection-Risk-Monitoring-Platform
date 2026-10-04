package com.bank.frauddetection.agent.tools;

import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.repository.TransactionRepository;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class TransactionContextTool implements AgentTool {

    private static final Logger log = LoggerFactory.getLogger(TransactionContextTool.class);
    private static final String TOOL_NAME = "TransactionContextTool";

    private final TransactionRepository transactionRepository;

    public TransactionContextTool(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    @Override
    public ToolResult execute(ToolContext ctx) {
        if (ctx.transactionId() == null) {
            return ToolResult.failure(TOOL_NAME, "transactionId is required");
        }
        try {
            return transactionRepository.findById(ctx.transactionId())
                    .map(tx -> {
                        // enforce tenant isolation
                        if (ctx.bankId() != null && tx.getBank() != null
                                && !ctx.bankId().equals(tx.getBank().getId())) {
                            log.warn("TOOL_BANK_ISOLATION_VIOLATION tool={} ctxBankId={} txBankId={}",
                                    TOOL_NAME, ctx.bankId(), tx.getBank().getId());
                            return ToolResult.failure(TOOL_NAME, "Cross-tenant access denied");
                        }
                        Map<String, Object> data = new HashMap<>();
                        data.put("transactionId", tx.getId());
                        data.put("reference", tx.getReference());
                        data.put("amount", tx.getAmount());
                        data.put("currency", tx.getCurrency());
                        data.put("channel", tx.getChannel());
                        data.put("sourceAccount", tx.getSourceAccount());
                        data.put("destinationAccount", tx.getDestinationAccount());
                        data.put("status", tx.getStatus().name());
                        data.put("riskLevel", tx.getRiskLevel().name());
                        data.put("riskScore", tx.getRiskScore());
                        data.put("fraudDecision", tx.getFraudDecision().name());
                        data.put("accountType", tx.getAccountType().name());
                        data.put("customerType", tx.getCustomerType().name());
                        data.put("beneficiaryTrusted", tx.isBeneficiaryTrusted());
                        data.put("knownDevice", tx.isKnownDevice());
                        data.put("knownLocation", tx.isKnownLocation());
                        data.put("transactionHour", tx.getTransactionHour() != null ? tx.getTransactionHour() : "UNKNOWN");
                        data.put("dailyTransactionPattern", tx.getDailyTransactionPattern().name());
                        data.put("country", tx.getCountry() != null ? tx.getCountry() : "UNKNOWN");
                        data.put("merchantCategory", tx.getMerchantCategory() != null ? tx.getMerchantCategory() : "UNKNOWN");
                        data.put("riskSummary", tx.getRiskSummary() != null ? tx.getRiskSummary() : "UNKNOWN");
                        data.put("customerId", tx.getCustomerId());
                        data.put("createdAt", tx.getCreatedAt().toString());
                        return ToolResult.success(TOOL_NAME, data);
                    })
                    .orElseGet(() -> ToolResult.failure(TOOL_NAME, "Transaction not found: " + ctx.transactionId()));
        } catch (Exception e) {
            log.warn("TOOL_EXECUTION_FAILED tool={} transactionId={} error={}", TOOL_NAME, ctx.transactionId(), e.getMessage());
            return ToolResult.failure(TOOL_NAME, e.getMessage());
        }
    }
}
