package com.bank.frauddetection.agent.tools;

import com.bank.frauddetection.entity.Transaction;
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
public class DeviceRiskTool implements AgentTool {

    private static final Logger log = LoggerFactory.getLogger(DeviceRiskTool.class);
    private static final String TOOL_NAME = "DeviceRiskTool";

    private final TransactionRepository transactionRepository;
    private final AlertRepository alertRepository;

    public DeviceRiskTool(TransactionRepository transactionRepository, AlertRepository alertRepository) {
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

            Map<String, Object> data = new HashMap<>();
            data.put("deviceId", tx.getDeviceId() != null ? tx.getDeviceId() : "UNKNOWN");
            data.put("knownDevice", tx.isKnownDevice());
            data.put("knownLocation", tx.isKnownLocation());
            data.put("ipAddress", tx.getIpAddress() != null ? tx.getIpAddress() : "UNKNOWN");

            if (tx.getDeviceId() != null) {
                Instant thirtyDaysAgo = Instant.now().minus(30, ChronoUnit.DAYS);
                // count transactions from this device in the bank in last 30 days
                long deviceTxCount = transactionRepository.search(
                        null, null, null, ctx.bankId(), null, thirtyDaysAgo, Instant.now()
                ).stream()
                        .filter(t -> tx.getDeviceId().equals(t.getDeviceId()))
                        .count();
                data.put("deviceTransactionCount30d", deviceTxCount);
            } else {
                data.put("deviceTransactionCount30d", "UNKNOWN");
            }

            return ToolResult.success(TOOL_NAME, data);
        } catch (Exception e) {
            log.warn("TOOL_EXECUTION_FAILED tool={} transactionId={} error={}", TOOL_NAME, ctx.transactionId(), e.getMessage());
            return ToolResult.failure(TOOL_NAME, e.getMessage());
        }
    }
}
