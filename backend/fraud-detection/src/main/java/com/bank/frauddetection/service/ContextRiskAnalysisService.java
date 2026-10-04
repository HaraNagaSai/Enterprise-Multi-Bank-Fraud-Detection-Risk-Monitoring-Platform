package com.bank.frauddetection.service;

import com.bank.frauddetection.dto.context.ContextRiskResponse;
import com.bank.frauddetection.entity.ContextRiskResult;
import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.enums.DailyTransactionPattern;
import com.bank.frauddetection.repository.AlertRepository;
import com.bank.frauddetection.repository.ContextRiskResultRepository;
import com.bank.frauddetection.repository.FraudCaseRepository;
import com.bank.frauddetection.repository.TransactionRepository;
import com.bank.frauddetection.util.RiskCalculator;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Layer 5 — Context Risk Analysis.
 * Runs AFTER the ML prediction and Rule Engine, BEFORE the Risk Assessment Agent.
 * Produces a ContextRiskResult stored to DB and used to enrich agent prompts.
 */
@Service
public class ContextRiskAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(ContextRiskAnalysisService.class);

    private final TransactionRepository transactionRepository;
    private final AlertRepository alertRepository;
    private final FraudCaseRepository fraudCaseRepository;
    private final ContextRiskResultRepository contextRiskResultRepository;

    public ContextRiskAnalysisService(
            TransactionRepository transactionRepository,
            AlertRepository alertRepository,
            FraudCaseRepository fraudCaseRepository,
            ContextRiskResultRepository contextRiskResultRepository
    ) {
        this.transactionRepository = transactionRepository;
        this.alertRepository = alertRepository;
        this.fraudCaseRepository = fraudCaseRepository;
        this.contextRiskResultRepository = contextRiskResultRepository;
    }

    /**
     * Analyse the full context for a suspicious transaction and persist result.
     * Called synchronously from FraudDetectionService for REVIEW and BLOCK decisions.
     *
     * @return the persisted ContextRiskResult
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ContextRiskResult analyse(Transaction transaction) {
        List<String> flags = new ArrayList<>();
        Long bankId = transaction.getBank() == null ? null : transaction.getBank().getId();
        String customerId = transaction.getCustomerId();
        Instant since30 = Instant.now().minus(30, ChronoUnit.DAYS);
        Instant since90 = Instant.now().minus(90, ChronoUnit.DAYS);

        // ── 1. Transaction History ──────────────────────────────────────────
        long txCount30 = transactionRepository.countByCustomerIdAndBankIdAndCreatedAtAfter(
                customerId, bankId, since30);
        int txHistoryScore = 0;
        if (txCount30 == 0) {
            txHistoryScore = 15;
            flags.add("NO_TRANSACTION_HISTORY");
        } else if (txCount30 > 50) {
            txHistoryScore = -5;
            flags.add("HIGH_TRANSACTION_VOLUME");
        }

        // ── 2. Customer Behaviour ──────────────────────────────────────────
        int custScore = 0;
        if (transaction.getDailyTransactionPattern() == DailyTransactionPattern.UNUSUAL) {
            custScore += 10;
            flags.add("UNUSUAL_BEHAVIOUR_PATTERN");
        }

        // ── 3. Beneficiary History ─────────────────────────────────────────
        int benScore = 0;
        if (!transaction.isBeneficiaryTrusted()) {
            benScore += 10;
            flags.add("UNTRUSTED_BENEFICIARY");
        } else {
            benScore -= 10;
            flags.add("TRUSTED_BENEFICIARY_HISTORY");
        }

        // ── 4. Device & Location ───────────────────────────────────────────
        int devScore = 0;
        if (!transaction.isKnownDevice()) {
            devScore += 10;
            flags.add("UNKNOWN_DEVICE");
        }
        if (!transaction.isKnownLocation()) {
            devScore += 5;
            flags.add("UNKNOWN_LOCATION");
        }

        // ── 5. Time Analysis ───────────────────────────────────────────────
        int timeScore = 0;
        Integer hour = transaction.getTransactionHour();
        if (hour != null && (hour < 6 || hour > 22)) {
            timeScore += 10;
            flags.add("UNUSUAL_TRANSACTION_HOUR");
        }

        // ── Previous alerts and fraud cases add context weight ─────────────
        long alertCount = alertRepository.countByCustomerIdAndBankIdAndCreatedAtAfter(
                customerId, bankId, since90);
        if (alertCount > 0) {
            txHistoryScore += (int) Math.min(alertCount * 5, 20);
            flags.add("PRIOR_ALERTS_" + alertCount);
        }

        long fraudCaseCount = fraudCaseRepository.countConfirmedFraudByCustomerIdAndBankId(customerId, bankId);
        if (fraudCaseCount > 0) {
            txHistoryScore += (int) Math.min(fraudCaseCount * 10, 30);
            flags.add("CONFIRMED_FRAUD_HISTORY");
        }

        int totalContext = txHistoryScore + custScore + benScore + devScore + timeScore;
        int clamped = RiskCalculator.clamp(totalContext);

        ContextRiskResult result = new ContextRiskResult();
        result.setTransactionId(transaction.getId());
        result.setBankId(bankId);
        result.setTransactionHistoryScore(txHistoryScore);
        result.setCustomerBehaviourScore(custScore);
        result.setBeneficiaryHistoryScore(benScore);
        result.setDeviceLocationScore(devScore);
        result.setTimeAnalysisScore(timeScore);
        result.setContextRiskScore(clamped);
        result.setContextFlags(String.join(",", flags));

        ContextRiskResult saved = contextRiskResultRepository.save(result);
        log.info("CONTEXT_RISK_ANALYSIS_COMPLETE transactionId={} contextScore={} flags={}",
                transaction.getId(), clamped, result.getContextFlags());
        return saved;
    }

    /** Fetch the latest context analysis for a transaction (read-only). */
    @Transactional(readOnly = true)
    public Optional<ContextRiskResponse> getLatest(Long transactionId) {
        return contextRiskResultRepository
                .findTopByTransactionIdOrderByCreatedAtDesc(transactionId)
                .map(ContextRiskResponse::from);
    }
}
