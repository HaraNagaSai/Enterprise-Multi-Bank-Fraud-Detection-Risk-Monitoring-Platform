package com.bank.frauddetection.agent.tools;

import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.enums.AlertStatus;
import com.bank.frauddetection.enums.RiskLevel;
import com.bank.frauddetection.repository.AlertRepository;
import com.bank.frauddetection.repository.TransactionRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class AlertHistoryTool implements AgentTool {

    private static final Logger log = LoggerFactory.getLogger(AlertHistoryTool.class);
    private static final String TOOL_NAME = "AlertHistoryTool";

    private final TransactionRepository transactionRepository;
    private final AlertRepository alertRepository;

    public AlertHistoryTool(TransactionRepository transactionRepository, AlertRepository alertRepository) {
        this.transactionRepository = transactionRepository;
        this.alertRepository = alertRepository;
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

            Instant ninetyDaysAgo = Instant.now().minus(90, ChronoUnit.DAYS);
            String customerId = tx.getCustomerId();

            // get alerts in last 90 days for this bank and filter by customer
            var recentAlerts = alertRepository.search(null, ctx.bankId(), null).stream()
                    .filter(a -> customerId.equals(a.getTransaction().getCustomerId()))
                    .filter(a -> a.getCreatedAt().isAfter(ninetyDaysAgo))
                    .toList();

            long totalCount = recentAlerts.size();
            long openCount = recentAlerts.stream()
                    .filter(a -> a.getStatus() == AlertStatus.OPEN || a.getStatus() == AlertStatus.IN_REVIEW)
                    .count();
            long criticalCount = recentAlerts.stream()
                    .filter(a -> a.getSeverity() == RiskLevel.CRITICAL)
                    .count();

            Map<String, Object> data = new HashMap<>();
            data.put("customerId", customerId);
            data.put("totalAlerts90d", totalCount);
            data.put("openAlerts90d", openCount);
            data.put("criticalAlerts90d", criticalCount);

            return ToolResult.success(TOOL_NAME, data);
        } catch (Exception e) {
            log.warn("TOOL_EXECUTION_FAILED tool={} transactionId={} error={}", TOOL_NAME, ctx.transactionId(), e.getMessage());
            return ToolResult.failure(TOOL_NAME, e.getMessage());
        }
    }
}
