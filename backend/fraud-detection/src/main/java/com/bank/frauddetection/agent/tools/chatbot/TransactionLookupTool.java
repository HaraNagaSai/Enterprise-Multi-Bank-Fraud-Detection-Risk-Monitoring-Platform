package com.bank.frauddetection.agent.tools.chatbot;

import com.bank.frauddetection.agent.tools.ToolResult;
import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.repository.TransactionRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Retrieves transaction data for the chatbot.
 * Enforces bankId isolation — a user can only see transactions belonging to their bank.
 * Returns ToolResult.failure() on missing record or cross-bank access (no data leak).
 */
@Component
public class TransactionLookupTool {

    private static final Logger log = LoggerFactory.getLogger(TransactionLookupTool.class);

    private final TransactionRepository transactionRepository;

    public TransactionLookupTool(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    public ToolResult execute(ChatToolContext ctx) {
        if (ctx.transactionId() == null) {
            return ToolResult.failure("TransactionLookupTool", "No transactionId provided");
        }

        Optional<Transaction> opt = transactionRepository.findById(ctx.transactionId());
        if (opt.isEmpty()) {
            return ToolResult.failure("TransactionLookupTool", "Transaction not found");
        }

        Transaction tx = opt.get();

        // Enforce tenant isolation
        Long txBankId = tx.getBank() != null ? tx.getBank().getId() : null;
        if (ctx.bankId() != null && !ctx.bankId().equals(txBankId)) {
            log.warn("CHATBOT_TENANT_VIOLATION actor={} actorBank={} txBank={}",
                    ctx.actorUsername(), ctx.bankId(), txBankId);
            return ToolResult.failure("TransactionLookupTool", "Transaction not found");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("transactionId", tx.getId());
        data.put("reference", tx.getReference());
        data.put("customerId", tx.getCustomerId());
        data.put("amount", tx.getAmount());
        data.put("currency", tx.getCurrency());
        data.put("channel", tx.getChannel());
        data.put("status", tx.getStatus().name());
        data.put("riskLevel", tx.getRiskLevel().name());
        data.put("riskScore", tx.getRiskScore());
        data.put("fraudDecision", tx.getFraudDecision().name());
        data.put("riskSummary", tx.getRiskSummary() != null ? tx.getRiskSummary() : "N/A");
        data.put("sourceAccount", tx.getSourceAccount());
        data.put("destinationAccount", tx.getDestinationAccount());
        data.put("country", tx.getCountry() != null ? tx.getCountry() : "UNKNOWN");
        data.put("merchantCategory", tx.getMerchantCategory() != null ? tx.getMerchantCategory() : "N/A");
        data.put("accountType", tx.getAccountType().name());
        data.put("customerType", tx.getCustomerType().name());
        data.put("beneficiaryTrusted", tx.isBeneficiaryTrusted());
        data.put("knownDevice", tx.isKnownDevice());
        data.put("knownLocation", tx.isKnownLocation());
        data.put("transactionHour", tx.getTransactionHour() != null ? tx.getTransactionHour() : "UNKNOWN");
        data.put("dailyPattern", tx.getDailyTransactionPattern().name());
        data.put("createdAt", tx.getCreatedAt().toString());

        return ToolResult.success("TransactionLookupTool", data);
    }
}
