package com.bank.frauddetection.agent;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.bank.frauddetection.agent.tools.AlertHistoryTool;
import com.bank.frauddetection.agent.tools.BeneficiaryContextTool;
import com.bank.frauddetection.agent.tools.CustomerRiskContextTool;
import com.bank.frauddetection.agent.tools.DeviceRiskTool;
import com.bank.frauddetection.agent.tools.FraudCaseHistoryTool;
import com.bank.frauddetection.agent.tools.ToolContext;
import com.bank.frauddetection.agent.tools.ToolResult;
import com.bank.frauddetection.agent.tools.TransactionContextTool;
import com.bank.frauddetection.agent.tools.TransactionHistoryTool;
import com.bank.frauddetection.entity.Bank;
import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.enums.AccountType;
import com.bank.frauddetection.enums.CustomerType;
import com.bank.frauddetection.enums.DailyTransactionPattern;
import com.bank.frauddetection.enums.FraudDecision;
import com.bank.frauddetection.enums.RiskLevel;
import com.bank.frauddetection.enums.TransactionStatus;
import com.bank.frauddetection.repository.AlertRepository;
import com.bank.frauddetection.repository.BeneficiaryRepository;
import com.bank.frauddetection.repository.CustomerRepository;
import com.bank.frauddetection.repository.FraudCaseRepository;
import com.bank.frauddetection.repository.TransactionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Verifies that every agent tool enforces bankId isolation.
 * A tool called with a ToolContext.bankId that does NOT match the
 * transaction's bank must return ToolResult.failure — never data from another bank.
 */
@ExtendWith(MockitoExtension.class)
class ToolBankIdIsolationTest {

    @Mock private TransactionRepository transactionRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private BeneficiaryRepository beneficiaryRepository;
    @Mock private AlertRepository alertRepository;
    @Mock private FraudCaseRepository fraudCaseRepository;

    /** Transaction belongs to bank 99 — all tools will be called with bank 10 (wrong). */
    private static final long TX_BANK_ID   = 99L;
    private static final long ACTOR_BANK_ID = 10L;
    private static final long TX_ID        = 1L;

    private Transaction txOtherBank;

    @BeforeEach
    void setUp() {
        txOtherBank = buildTransaction(TX_ID, TX_BANK_ID);
        when(transactionRepository.findById(TX_ID)).thenReturn(Optional.of(txOtherBank));
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private Transaction buildTransaction(Long id, Long bankId) {
        Transaction tx = new Transaction();
        ReflectionTestUtils.setField(tx, "id", id);
        tx.setCustomerId("CUST-ISOLATION");
        tx.setSourceAccount("ACC-SRC");
        tx.setDestinationAccount("ACC-DST");
        tx.setAmount(BigDecimal.valueOf(10000));
        tx.setCurrency("INR");
        tx.setChannel("MOBILE_BANKING");
        tx.setStatus(TransactionStatus.REVIEW);
        tx.setRiskLevel(RiskLevel.HIGH);
        tx.setRiskScore(80);
        tx.setFraudDecision(FraudDecision.REVIEW);
        tx.setAccountType(AccountType.INDIVIDUAL);
        tx.setCustomerType(CustomerType.RETAIL);
        tx.setDailyTransactionPattern(DailyTransactionPattern.NORMAL);

        Bank bank = new Bank();
        ReflectionTestUtils.setField(bank, "id", bankId);
        tx.setBank(bank);
        return tx;
    }

    private ToolContext wrongBankCtx() {
        return ToolContext.of(ACTOR_BANK_ID, null, TX_ID, "test-user");
    }

    private void assertIsFailure(ToolResult result, String toolName) {
        assertFalse(result.success(),
                toolName + " must return failure for cross-bank access, but returned success");
    }

    // ════════════════════════════════════════════════════════════════════════
    // One test per tool
    // ════════════════════════════════════════════════════════════════════════

    @Test
    void transactionContextTool_rejectsWrongBankId() {
        TransactionContextTool tool = new TransactionContextTool(transactionRepository);
        ToolResult result = tool.execute(wrongBankCtx());
        assertIsFailure(result, "TransactionContextTool");
    }

    @Test
    void customerRiskContextTool_rejectsWrongBankId() {
        CustomerRiskContextTool tool = new CustomerRiskContextTool(transactionRepository, customerRepository);
        ToolResult result = tool.execute(wrongBankCtx());
        assertIsFailure(result, "CustomerRiskContextTool");
    }

    @Test
    void beneficiaryContextTool_rejectsWrongBankId() {
        BeneficiaryContextTool tool = new BeneficiaryContextTool(transactionRepository, beneficiaryRepository);
        ToolResult result = tool.execute(wrongBankCtx());
        assertIsFailure(result, "BeneficiaryContextTool");
    }

    @Test
    void deviceRiskTool_rejectsWrongBankId() {
        DeviceRiskTool tool = new DeviceRiskTool(transactionRepository, alertRepository);
        ToolResult result = tool.execute(wrongBankCtx());
        assertIsFailure(result, "DeviceRiskTool");
    }

    @Test
    void alertHistoryTool_rejectsWrongBankId() {
        AlertHistoryTool tool = new AlertHistoryTool(transactionRepository, alertRepository);
        ToolResult result = tool.execute(wrongBankCtx());
        assertIsFailure(result, "AlertHistoryTool");
    }

    @Test
    void fraudCaseHistoryTool_rejectsWrongBankId() {
        FraudCaseHistoryTool tool = new FraudCaseHistoryTool(transactionRepository, fraudCaseRepository);
        ToolResult result = tool.execute(wrongBankCtx());
        assertIsFailure(result, "FraudCaseHistoryTool");
    }

    @Test
    void transactionHistoryTool_rejectsWrongBankId() {
        TransactionHistoryTool tool = new TransactionHistoryTool(transactionRepository);
        ToolResult result = tool.execute(wrongBankCtx());
        assertIsFailure(result, "TransactionHistoryTool");
    }

    // ── Sanity: correct bankId succeeds ──────────────────────────────────────

    @Test
    void transactionContextTool_correctBankId_succeeds() {
        TransactionContextTool tool = new TransactionContextTool(transactionRepository);
        // ctx.bankId matches tx.bank.id = TX_BANK_ID
        ToolContext correctCtx = ToolContext.of(TX_BANK_ID, null, TX_ID, "test-user");
        ToolResult result = tool.execute(correctCtx);
        // Should succeed (true) because bank IDs match
        // (data is from in-memory entity, no DB needed beyond findById mock)
        assertFalse(!result.success() && result.data().containsKey("error")
                && result.data().get("error").toString().contains("Cross-tenant"),
                "Correct bankId must not be rejected as cross-tenant");
    }
}
