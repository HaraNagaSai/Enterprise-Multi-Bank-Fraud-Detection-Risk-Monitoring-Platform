package com.bank.frauddetection.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bank.frauddetection.agent.entity.AlertPrioritizationResult;
import com.bank.frauddetection.agent.enums.AgentExecutionStatus;
import com.bank.frauddetection.agent.llm.StubLLMProvider;
import com.bank.frauddetection.agent.prompt.PromptBuilder;
import com.bank.frauddetection.agent.repository.AlertPrioritizationResultRepository;
import com.bank.frauddetection.agent.service.AlertPrioritizationAgentService;
import com.bank.frauddetection.agent.tools.AlertHistoryTool;
import com.bank.frauddetection.agent.tools.FraudCaseHistoryTool;
import com.bank.frauddetection.agent.tools.ToolResult;
import com.bank.frauddetection.agent.tools.TransactionContextTool;
import com.bank.frauddetection.agent.validation.AgentOutputValidator;
import com.bank.frauddetection.entity.Alert;
import com.bank.frauddetection.entity.Bank;
import com.bank.frauddetection.entity.FraudCase;
import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.enums.FraudCaseStatus;
import com.bank.frauddetection.enums.FraudDecision;
import com.bank.frauddetection.enums.RiskLevel;
import com.bank.frauddetection.enums.TransactionStatus;
import com.bank.frauddetection.repository.AlertRepository;
import com.bank.frauddetection.service.AuditService;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AlertPrioritizationAgentServiceTest {

    @Mock private AlertRepository alertRepository;
    @Mock private AlertPrioritizationResultRepository resultRepository;
    @Mock private PromptBuilder promptBuilder;
    @Mock private AuditService auditService;
    @Mock private TransactionContextTool transactionContextTool;
    @Mock private AlertHistoryTool alertHistoryTool;
    @Mock private FraudCaseHistoryTool fraudCaseHistoryTool;

    private AlertPrioritizationAgentService service;

    @BeforeEach
    void setUp() {
        // AlertService removed from constructor — circular dependency was fixed
        service = new AlertPrioritizationAgentService(
                alertRepository,
                resultRepository,
                new StubLLMProvider(),
                promptBuilder,
                new AgentOutputValidator(),
                auditService,
                transactionContextTool,
                alertHistoryTool,
                fraudCaseHistoryTool
        );
        ReflectionTestUtils.setField(service, "agentEnabled", true);
        ReflectionTestUtils.setField(service, "promptVersion", "v1");

        when(transactionContextTool.execute(any())).thenReturn(ToolResult.success("TransactionContextTool", Map.of()));
        when(alertHistoryTool.execute(any())).thenReturn(ToolResult.success("AlertHistoryTool", Map.of()));
        when(fraudCaseHistoryTool.execute(any())).thenReturn(ToolResult.success("FraudCaseHistoryTool", Map.of()));
        when(promptBuilder.build(any())).thenReturn("test evidence");
        when(resultRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Alert buildAlert(Long alertId, Long bankId, RiskLevel severity) {
        Alert alert = new Alert();
        ReflectionTestUtils.setField(alert, "id", alertId);
        alert.setSeverity(severity);
        alert.setTitle("Alert " + alertId);
        alert.setMessage("Test message");

        Transaction tx = new Transaction();
        ReflectionTestUtils.setField(tx, "id", 100L + alertId);
        tx.setAmount(BigDecimal.valueOf(50000));
        tx.setCurrency("INR");
        tx.setStatus(TransactionStatus.REVIEW);
        tx.setRiskLevel(severity);
        tx.setFraudDecision(FraudDecision.REVIEW);
        tx.setCustomerId("CUST-001");
        tx.setSourceAccount("ACC-001");
        tx.setDestinationAccount("ACC-002");
        tx.setChannel("MOBILE_BANKING");

        if (bankId != null) {
            Bank bank = new Bank();
            ReflectionTestUtils.setField(bank, "id", bankId);
            tx.setBank(bank);
        }

        FraudCase fc = new FraudCase();
        ReflectionTestUtils.setField(fc, "id", 200L + alertId);
        fc.setTransaction(tx);
        fc.setRiskLevel(severity);
        fc.setDecision(FraudDecision.REVIEW);
        fc.setStatus(FraudCaseStatus.OPEN);
        fc.setReason("Test reason");
        fc.setRiskScore(75);

        alert.setFraudCase(fc);
        alert.setTransaction(tx);
        return alert;
    }

    @Test
    void criticalAlert_completesWithCOMPLETEDStatus() {
        when(alertRepository.findById(1L)).thenReturn(Optional.of(buildAlert(1L, 10L, RiskLevel.CRITICAL)));

        service.prioritizeAsync(1L, 10L);

        ArgumentCaptor<AlertPrioritizationResult> captor = ArgumentCaptor.forClass(AlertPrioritizationResult.class);
        verify(resultRepository).save(captor.capture());
        assertEquals(AgentExecutionStatus.COMPLETED, captor.getValue().getExecutionStatus());
    }

    @Test
    void highAlert_completesSuccessfully() {
        when(alertRepository.findById(2L)).thenReturn(Optional.of(buildAlert(2L, 10L, RiskLevel.HIGH)));

        service.prioritizeAsync(2L, 10L);

        ArgumentCaptor<AlertPrioritizationResult> captor = ArgumentCaptor.forClass(AlertPrioritizationResult.class);
        verify(resultRepository).save(captor.capture());
        assertEquals(AgentExecutionStatus.COMPLETED, captor.getValue().getExecutionStatus());
    }

    @Test
    void missingData_returnsGracefulResult() {
        Alert alert = buildAlert(3L, 10L, RiskLevel.MEDIUM);
        when(alertRepository.findById(3L)).thenReturn(Optional.of(alert));
        when(transactionContextTool.execute(any())).thenReturn(
                ToolResult.failure("TransactionContextTool", "not found"));

        service.prioritizeAsync(3L, 10L);

        ArgumentCaptor<AlertPrioritizationResult> captor = ArgumentCaptor.forClass(AlertPrioritizationResult.class);
        verify(resultRepository).save(captor.capture());
        assertEquals(AgentExecutionStatus.COMPLETED, captor.getValue().getExecutionStatus());
    }

    @Test
    void invalidLlmResponse_savesINVALID_OUTPUT() {
        // AlertService removed from constructor — circular dependency was fixed
        AlertPrioritizationAgentService badService = new AlertPrioritizationAgentService(
                alertRepository,
                resultRepository,
                (sys, usr) -> "NOT JSON",
                promptBuilder,
                new AgentOutputValidator(),
                auditService,
                transactionContextTool,
                alertHistoryTool,
                fraudCaseHistoryTool
        );
        ReflectionTestUtils.setField(badService, "agentEnabled", true);
        ReflectionTestUtils.setField(badService, "promptVersion", "v1");

        when(alertRepository.findById(4L)).thenReturn(Optional.of(buildAlert(4L, 10L, RiskLevel.HIGH)));

        badService.prioritizeAsync(4L, 10L);

        ArgumentCaptor<AlertPrioritizationResult> captor = ArgumentCaptor.forClass(AlertPrioritizationResult.class);
        verify(resultRepository).save(captor.capture());
        assertEquals(AgentExecutionStatus.INVALID_OUTPUT, captor.getValue().getExecutionStatus());
    }

    @Test
    void crossTenantAccess_savesFailure() {
        // Alert belongs to bank 20, agent called with bank 10
        when(alertRepository.findById(5L)).thenReturn(Optional.of(buildAlert(5L, 20L, RiskLevel.HIGH)));

        service.prioritizeAsync(5L, 10L);

        ArgumentCaptor<AlertPrioritizationResult> captor = ArgumentCaptor.forClass(AlertPrioritizationResult.class);
        verify(resultRepository).save(captor.capture());
        assertEquals(AgentExecutionStatus.AGENT_UNAVAILABLE, captor.getValue().getExecutionStatus());
    }

    @Test
    void alertNotFound_savesAGENT_UNAVAILABLE() {
        when(alertRepository.findById(6L)).thenReturn(Optional.empty());

        service.prioritizeAsync(6L, 10L);

        ArgumentCaptor<AlertPrioritizationResult> captor = ArgumentCaptor.forClass(AlertPrioritizationResult.class);
        verify(resultRepository).save(captor.capture());
        assertEquals(AgentExecutionStatus.AGENT_UNAVAILABLE, captor.getValue().getExecutionStatus());
    }

    @Test
    void agentUnavailable_disabled_savesAGENT_DISABLED() {
        ReflectionTestUtils.setField(service, "agentEnabled", false);
        when(alertRepository.findById(7L)).thenReturn(Optional.of(buildAlert(7L, 10L, RiskLevel.HIGH)));

        service.prioritizeAsync(7L, 10L);

        ArgumentCaptor<AlertPrioritizationResult> captor = ArgumentCaptor.forClass(AlertPrioritizationResult.class);
        verify(resultRepository).save(captor.capture());
        assertEquals(AgentExecutionStatus.AGENT_DISABLED, captor.getValue().getExecutionStatus());
        verify(promptBuilder, never()).build(any());
    }
}
