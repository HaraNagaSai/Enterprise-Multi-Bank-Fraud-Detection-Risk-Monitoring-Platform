package com.bank.frauddetection.agent.tools;

import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.repository.TransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class TransactionHistoryTool implements AgentTool {

    private static final Logger log = LoggerFactory.getLogger(TransactionHistoryTool.class);
    private static final String TOOL_NAME = "TransactionHistoryTool";

    private final TransactionRepository transactionRepository;

    public TransactionHistoryTool(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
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

            Instant thirtyDaysAgo = Instant.now().minus(30, ChronoUnit.DAYS);
            String customerId = tx.getCustomerId();

            List<Transaction> recentTxs = transactionRepository.search(
                    customerId, null, null, ctx.bankId(), null, thirtyDaysAgo, Instant.now()
            );

            long count = recentTxs.size();
            BigDecimal total = recentTxs.stream()
                    .map(Transaction::getAmount)
                    .filter(a -> a != null)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal average = count > 0
                    ? total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            Map<String, Object> data = new HashMap<>();
            data.put("customerId", customerId);
            data.put("transactionCount30d", count);
            data.put("totalAmount30d", total);
            data.put("averageAmount30d", average);

            return ToolResult.success(TOOL_NAME, data);
        } catch (Exception e) {
            log.warn("TOOL_EXECUTION_FAILED tool={} transactionId={} error={}", TOOL_NAME, ctx.transactionId(), e.getMessage());
            return ToolResult.failure(TOOL_NAME, e.getMessage());
        }
    }
}
