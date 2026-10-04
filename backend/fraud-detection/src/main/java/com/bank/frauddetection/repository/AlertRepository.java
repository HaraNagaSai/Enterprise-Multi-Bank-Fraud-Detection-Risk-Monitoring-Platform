package com.bank.frauddetection.repository;

import com.bank.frauddetection.entity.Alert;
import com.bank.frauddetection.enums.AlertStatus;
import java.util.List;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertRepository extends JpaRepository<Alert, Long> {
    List<Alert> findByFraudCaseId(Long fraudCaseId);

    long countByStatus(AlertStatus status);

    List<Alert> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant start, Instant end);

    void deleteByTransactionId(Long transactionId);

    @EntityGraph(attributePaths = {"transaction", "fraudCase"})
    @Query("""
            select a from Alert a
            where (:status is null or a.status = :status)
              and (:bankId is null or a.transaction.bank.id = :bankId)
              and (:branchId is null or a.transaction.branch.id = :branchId)
            order by a.createdAt desc
            """)
    List<Alert> search(
            @Param("status") AlertStatus status,
            @Param("bankId") Long bankId,
            @Param("branchId") Long branchId
    );

    @Query("""
            select count(a) from Alert a
            where a.transaction.customerId = :customerId
              and (:bankId is null or a.transaction.bank.id = :bankId)
              and a.createdAt >= :since
            """)
    long countByCustomerIdAndBankIdAndCreatedAtAfter(
            @Param("customerId") String customerId,
            @Param("bankId") Long bankId,
            @Param("since") java.time.Instant since);
}
