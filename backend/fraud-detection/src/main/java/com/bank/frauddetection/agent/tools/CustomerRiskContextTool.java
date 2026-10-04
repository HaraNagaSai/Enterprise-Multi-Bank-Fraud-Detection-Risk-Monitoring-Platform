package com.bank.frauddetection.agent.tools;

import com.bank.frauddetection.entity.Customer;
import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.repository.CustomerRepository;
import com.bank.frauddetection.repository.TransactionRepository;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class CustomerRiskContextTool implements AgentTool {

    private static final Logger log = LoggerFactory.getLogger(CustomerRiskContextTool.class);
    private static final String TOOL_NAME = "CustomerRiskContextTool";

    private final TransactionRepository transactionRepository;
    private final CustomerRepository customerRepository;

    public CustomerRiskContextTool(TransactionRepository transactionRepository, CustomerRepository customerRepository) {
        this.transactionRepository = transactionRepository;
        this.customerRepository = customerRepository;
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
            Map<String, Object> data = new HashMap<>();
            data.put("customerId", customerId);

            customerRepository.findByCustomerId(customerId).ifPresentOrElse(c -> {
                // ensure customer belongs to same bank
                if (ctx.bankId() != null && c.getBank() != null && !ctx.bankId().equals(c.getBank().getId())) {
                    data.put("status", "UNKNOWN");
                    data.put("customerType", "UNKNOWN");
                    data.put("accountStatus", "UNKNOWN");
                } else {
                    data.put("status", c.getStatus().name());
                    data.put("customerType", c.getCustomerType().name());
                    data.put("fullName", "REDACTED");
                    data.put("email", "REDACTED");
                }
            }, () -> {
                data.put("status", "UNKNOWN");
                data.put("customerType", tx.getCustomerType().name());
            });

            return ToolResult.success(TOOL_NAME, data);
        } catch (Exception e) {
            log.warn("TOOL_EXECUTION_FAILED tool={} transactionId={} error={}", TOOL_NAME, ctx.transactionId(), e.getMessage());
            return ToolResult.failure(TOOL_NAME, e.getMessage());
        }
    }
}
