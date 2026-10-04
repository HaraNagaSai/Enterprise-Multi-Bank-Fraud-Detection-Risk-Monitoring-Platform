package com.bank.frauddetection.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bank.frauddetection.dto.fraud.FraudAnalysisResponse;
import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.enums.AccountType;
import com.bank.frauddetection.enums.CustomerType;
import com.bank.frauddetection.enums.DailyTransactionPattern;
import com.bank.frauddetection.enums.FraudDecision;
import com.bank.frauddetection.enums.RiskLevel;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class RuleEngineServiceTest {

    private final RuleEngineService ruleEngineService = new RuleEngineService();

    @Test
    void normalNewContextTransactionCanStayLowRisk() {
        Transaction transaction = baseTransaction();

        FraudAnalysisResponse analysis = ruleEngineService.analyze(transaction, 0.02);

        assertEquals(RiskLevel.LOW, analysis.riskLevel());
        assertEquals(FraudDecision.APPROVE, analysis.decision());
        assertTrue(analysis.riskScore() < 31);
    }

    @Test
    void mediumMlScoreRemainsReview() {
        Transaction transaction = baseTransaction();

        FraudAnalysisResponse analysis = ruleEngineService.analyze(transaction, 0.20);

        assertEquals(RiskLevel.MEDIUM, analysis.riskLevel());
        assertEquals(FraudDecision.REVIEW, analysis.decision());
    }

    @Test
    void highAmountAndUnusualContextBecomeHighRisk() {
        Transaction transaction = baseTransaction();
        transaction.setAmount(new BigDecimal("1000000"));
        transaction.setOldbalanceOrg(new BigDecimal("1000000"));
        transaction.setNewbalanceOrig(BigDecimal.ZERO);
        transaction.setOldbalanceDest(new BigDecimal("10000"));
        transaction.setNewbalanceDest(new BigDecimal("1010000"));
        transaction.setDailyTransactionPattern(DailyTransactionPattern.UNUSUAL);

        FraudAnalysisResponse analysis = ruleEngineService.analyze(transaction, 0.20);

        assertEquals(RiskLevel.HIGH, analysis.riskLevel());
        assertEquals(FraudDecision.BLOCK, analysis.decision());
    }

    @Test
    void balanceMismatchCanEscalateToCritical() {
        Transaction transaction = baseTransaction();
        transaction.setAmount(new BigDecimal("1000000"));
        transaction.setOldbalanceOrg(new BigDecimal("1000000"));
        transaction.setNewbalanceOrig(new BigDecimal("1000000"));
        transaction.setOldbalanceDest(new BigDecimal("10000"));
        transaction.setNewbalanceDest(new BigDecimal("10000"));
        transaction.setDailyTransactionPattern(DailyTransactionPattern.UNUSUAL);

        FraudAnalysisResponse analysis = ruleEngineService.analyze(transaction, 0.35);

        assertEquals(RiskLevel.CRITICAL, analysis.riskLevel());
        assertEquals(FraudDecision.BLOCK, analysis.decision());
        assertTrue(analysis.triggeredRules().contains("ORIGIN_BALANCE_MISMATCH:+20"));
        assertTrue(analysis.triggeredRules().contains("DESTINATION_BALANCE_MISMATCH:+10"));
    }

    private Transaction baseTransaction() {
        Transaction transaction = new Transaction();
        transaction.setReference("TXN-TEST");
        transaction.setCustomerId("CUST-1");
        transaction.setSourceAccount("ACC-1");
        transaction.setDestinationAccount("ACC-2");
        transaction.setAmount(new BigDecimal("1000"));
        transaction.setCurrency("INR");
        transaction.setChannel("MOBILE_BANKING");
        transaction.setAccountType(AccountType.INDIVIDUAL);
        transaction.setCustomerType(CustomerType.RETAIL);
        transaction.setBeneficiaryTrusted(false);
        transaction.setKnownDevice(false);
        transaction.setKnownLocation(false);
        transaction.setTransactionHour(11);
        transaction.setDailyTransactionPattern(DailyTransactionPattern.NORMAL);
        transaction.setTransactionType("TRANSFER");
        transaction.setOldbalanceOrg(new BigDecimal("50000"));
        transaction.setNewbalanceOrig(new BigDecimal("49000"));
        transaction.setOldbalanceDest(new BigDecimal("10000"));
        transaction.setNewbalanceDest(new BigDecimal("11000"));
        return transaction;
    }
}
