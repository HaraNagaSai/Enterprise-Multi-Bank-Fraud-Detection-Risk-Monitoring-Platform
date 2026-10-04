package com.bank.frauddetection.agent.tools;

import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.repository.BeneficiaryRepository;
import com.bank.frauddetection.repository.TransactionRepository;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class BeneficiaryContextTool implements AgentTool {

    private static final Logger log = LoggerFactory.getLogger(BeneficiaryContextTool.class);
    private static final String TOOL_NAME = "BeneficiaryContextTool";

    private final TransactionRepository transactionRepository;
    private final BeneficiaryRepository beneficiaryRepository;

    public BeneficiaryContextTool(TransactionRepository transactionRepository, BeneficiaryRepository beneficiaryRepository) {
        this.transactionRepository = transactionRepository;
        this.beneficiaryRepository = beneficiaryRepository;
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

            Map<String, Object> data = new HashMap<>();
            data.put("destinationAccount", tx.getDestinationAccount());

            beneficiaryRepository.findByAccountAccountNumberAndBeneficiaryAccount(
                    tx.getSourceAccount(), tx.getDestinationAccount()
            ).ifPresentOrElse(b -> {
                // verify beneficiary is in same bank
                if (ctx.bankId() != null && b.getAccount().getBank() != null
                        && !ctx.bankId().equals(b.getAccount().getBank().getId())) {
                    data.put("trustScore", "UNKNOWN");
                    data.put("usageCount", "UNKNOWN");
                    data.put("known", false);
                } else {
                    data.put("trustScore", b.getTrustScore());
                    data.put("usageCount", b.getUsageCount());
                    data.put("known", true);
                }
            }, () -> {
                data.put("trustScore", "UNKNOWN");
                data.put("usageCount", 0);
                data.put("known", false);
            });

            data.put("beneficiaryTrusted", tx.isBeneficiaryTrusted());
            return ToolResult.success(TOOL_NAME, data);
        } catch (Exception e) {
            log.warn("TOOL_EXECUTION_FAILED tool={} transactionId={} error={}", TOOL_NAME, ctx.transactionId(), e.getMessage());
            return ToolResult.failure(TOOL_NAME, e.getMessage());
        }
    }
}
