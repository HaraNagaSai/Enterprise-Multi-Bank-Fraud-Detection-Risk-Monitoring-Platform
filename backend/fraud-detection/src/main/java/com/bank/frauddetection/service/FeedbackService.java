package com.bank.frauddetection.service;

import com.bank.frauddetection.dto.feedback.FeedbackRequest;
import com.bank.frauddetection.dto.feedback.FeedbackResponse;
import com.bank.frauddetection.dto.feedback.FeedbackSummaryResponse;
import com.bank.frauddetection.entity.FeedbackEntry;
import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.entity.User;
import com.bank.frauddetection.enums.AnalystVerdict;
import com.bank.frauddetection.enums.AuditEventType;
import com.bank.frauddetection.enums.AuditStatus;
import com.bank.frauddetection.enums.RoleType;
import com.bank.frauddetection.exception.BusinessException;
import com.bank.frauddetection.exception.ResourceNotFoundException;
import com.bank.frauddetection.repository.FeedbackEntryRepository;
import com.bank.frauddetection.repository.TransactionRepository;
import com.bank.frauddetection.repository.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gap 5 — Feedback Service (Layer 11: Feedback Loop).
 * Records analyst verdicts so they can feed model retraining
 * and rule optimisation pipelines.
 */
@Service
public class FeedbackService {

    private static final Logger log = LoggerFactory.getLogger(FeedbackService.class);

    private final FeedbackEntryRepository feedbackEntryRepository;
    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public FeedbackService(FeedbackEntryRepository feedbackEntryRepository,
                           TransactionRepository transactionRepository,
                           UserRepository userRepository,
                           AuditService auditService) {
        this.feedbackEntryRepository = feedbackEntryRepository;
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional
    public FeedbackResponse submitFeedback(FeedbackRequest req, String actorUsername) {
        User actor = findUser(actorUsername);

        Transaction transaction = transactionRepository.findById(req.transactionId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Transaction not found: " + req.transactionId()));
        ensureCanAccess(actor, transaction);

        FeedbackEntry entry = new FeedbackEntry();
        entry.setTransactionId(req.transactionId());
        entry.setFraudCaseId(req.fraudCaseId());
        entry.setBankId(transaction.getBank() == null ? null : transaction.getBank().getId());
        entry.setAnalystUserId(actor.getId());
        entry.setOriginalDecision(transaction.getFraudDecision() == null
                ? "UNKNOWN" : transaction.getFraudDecision().name());
        entry.setAnalystVerdict(req.analystVerdict());
        entry.setConfidence(req.confidence());
        entry.setNotes(req.notes());
        entry.setMlRiskScore(transaction.getRiskScore());
        entry.setFinalRiskLevel(transaction.getRiskLevel() == null
                ? null : transaction.getRiskLevel().name());

        FeedbackEntry saved = feedbackEntryRepository.save(entry);

        auditService.log(AuditEventType.TRANSACTION_REVIEWED, actor, null,
                entry.getBankId(),
                "Analyst feedback submitted for transaction " + req.transactionId()
                        + " verdict=" + req.analystVerdict(),
                AuditStatus.SUCCESS);

        log.info("FEEDBACK_SUBMITTED id={} transactionId={} verdict={} analyst={}",
                saved.getId(), req.transactionId(), req.analystVerdict(), actorUsername);

        return FeedbackResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<FeedbackResponse> getByTransaction(Long transactionId, String actorUsername) {
        User actor = findUser(actorUsername);
        Transaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));
        ensureCanAccess(actor, tx);
        return feedbackEntryRepository.findByTransactionId(transactionId)
                .stream().map(FeedbackResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<FeedbackResponse> getByFraudCase(Long fraudCaseId) {
        return feedbackEntryRepository.findByFraudCaseId(fraudCaseId)
                .stream().map(FeedbackResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public Page<FeedbackResponse> listRecent(Long bankId, int page, int size) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by("submittedAt").descending());
        Page<FeedbackEntry> entries = bankId == null
                ? feedbackEntryRepository.findAllByOrderBySubmittedAtDesc(pageRequest)
                : feedbackEntryRepository.findByBankIdOrderBySubmittedAtDesc(bankId, pageRequest);
        return entries.map(FeedbackResponse::from);
    }

    @Transactional(readOnly = true)
    public FeedbackSummaryResponse summary(Long bankId, int days) {
        Instant since = Instant.now().minus(days, ChronoUnit.DAYS);
        List<Object[]> raw = feedbackEntryRepository.verdictSummary(bankId, since);

        Map<String, Long> counts = new HashMap<>();
        for (AnalystVerdict v : AnalystVerdict.values()) counts.put(v.name(), 0L);
        for (Object[] row : raw) counts.put(row[0].toString(), (Long) row[1]);

        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        long tp = counts.getOrDefault(AnalystVerdict.TRUE_POSITIVE.name(), 0L);
        long fp = counts.getOrDefault(AnalystVerdict.FALSE_POSITIVE.name(), 0L);
        double tpr = total == 0 ? 0.0 : (double) tp / total;
        double fpr = total == 0 ? 0.0 : (double) fp / total;

        return new FeedbackSummaryResponse(total, counts, tpr, fpr);
    }

    private void ensureCanAccess(User actor, Transaction transaction) {
        boolean isPlatform = actor.getRoles().stream()
                .anyMatch(r -> r.getName() == RoleType.PLATFORM_ADMIN
                        || r.getName() == RoleType.SUPER_ADMIN);
        if (isPlatform) return;
        if (actor.getBank() == null || transaction.getBank() == null
                || !actor.getBank().getId().equals(transaction.getBank().getId())) {
            throw new BusinessException("Cannot access another bank's transaction data.");
        }
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmail(username))
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));
    }
}
