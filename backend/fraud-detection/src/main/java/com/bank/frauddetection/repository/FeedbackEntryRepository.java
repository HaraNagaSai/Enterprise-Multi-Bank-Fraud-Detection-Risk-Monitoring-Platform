package com.bank.frauddetection.repository;

import com.bank.frauddetection.entity.FeedbackEntry;
import com.bank.frauddetection.enums.AnalystVerdict;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FeedbackEntryRepository extends JpaRepository<FeedbackEntry, Long> {

    List<FeedbackEntry> findByTransactionId(Long transactionId);

    List<FeedbackEntry> findByFraudCaseId(Long fraudCaseId);

    Page<FeedbackEntry> findByBankIdOrderBySubmittedAtDesc(Long bankId, Pageable pageable);

    Page<FeedbackEntry> findAllByOrderBySubmittedAtDesc(Pageable pageable);

    @Query("""
            SELECT f FROM FeedbackEntry f
            WHERE (:bankId IS NULL OR f.bankId = :bankId)
              AND f.submittedAt >= :since
            ORDER BY f.submittedAt DESC
            """)
    List<FeedbackEntry> findRecentFeedback(
            @Param("bankId") Long bankId,
            @Param("since") Instant since);

    @Query("""
            SELECT f.analystVerdict, COUNT(f)
            FROM FeedbackEntry f
            WHERE (:bankId IS NULL OR f.bankId = :bankId)
              AND f.submittedAt >= :since
            GROUP BY f.analystVerdict
            """)
    List<Object[]> verdictSummary(
            @Param("bankId") Long bankId,
            @Param("since") Instant since);

    long countByAnalystVerdictAndBankId(AnalystVerdict verdict, Long bankId);
}
