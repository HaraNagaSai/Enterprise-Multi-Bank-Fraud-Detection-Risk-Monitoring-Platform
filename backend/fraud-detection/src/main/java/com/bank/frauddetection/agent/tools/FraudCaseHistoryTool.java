package com.bank.frauddetection.agent.tools;

import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.enums.FraudCaseStatus;
import com.bank.frauddetection.repository.FraudCaseRepository;
import com.bank.frauddetection.repository.TransactionRepository;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class FraudCaseHistoryTool implements AgentTool {

    private static final Logger log = LoggerFactory.getLogger(FraudCaseHistoryTool.class);
    private static final String TOOL_NAME = "FraudCaseHistoryTool";

    private final TransactionRepository transactionRepository;
    private final FraudCaseRepository fraudCaseRepository;

    public FraudCaseHistoryTool(TransactionRepository transactionRepository, FraudCaseRepository fraudCaseRepository) {
        this.transactionRepository = transactionRepository;
        this.fraudCaseRepository = fraudCaseRepository;
    }

    @Override
    public ToolResult execute(ToolContext ctx) {
        if (ctx.transactionId() == null) {
            return ToolResult.failure(TOOL_NAME, "transactionId is required");
        }
        try {
            Transaction tx = transactionRepository.findById(ctx.transactionId()).orElse(null);
            if (tx == null) {
                return ToolResult.failure(TOOL_NAME, "Transaction not found");
            }
            // enforce tenant isolation
            if (ctx.bankId() != null && tx.getBank() != null
                    && !ctx.bankId().equals(tx.getBank().getId())) {
                log.warn("TOOL_BANK_ISOLATION_VIOLATION tool={} ctxBankId={} txBankId={}",
                        TOOL_NAME, ctx.bankId(), tx.getBank().getId());
                return ToolResult.failure(TOOL_NAME, "Cross-tenant access denied");
            }

            String customerId = tx.getCustomerId();

            long confirmedFraudCount = fraudCaseRepository.search(ctx.bankId(), null).stream()
                    .filter(fc -> customerId.equals(fc.getTransaction().getCustomerId()))
                    .filter(fc -> fc.getStatus() == FraudCaseStatus.CONFIRMED_FRAUD)
                    .count();

            long totalCaseCount = fraudCaseRepository.search(ctx.bankId(), null).stream()
                    .filter(fc -> customerId.equals(fc.getTransaction().getCustomerId()))
                    .count();

            Map<String, Object> data = new HashMap<>();
            data.put("customerId", customerId);
            data.put("confirmedFraudCases", confirmedFraudCount);
            data.put("totalFraudCases", totalCaseCount);

            return ToolResult.success(TOOL_NAME, data);
        } catch (Exception e) {
            log.warn("TOOL_EXECUTION_FAILED tool={} transactionId={} error={}", TOOL_NAME, ctx.transactionId(), e.getMessage());
            return ToolResult.failure(TOOL_NAME, e.getMessage());
        }
    }
}
