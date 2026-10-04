package com.bank.frauddetection.repository;

import com.bank.frauddetection.entity.FraudCase;
import java.util.List;
import java.util.Optional;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FraudCaseRepository extends JpaRepository<FraudCase, Long> {
    Optional<FraudCase> findByTransactionId(Long transactionId);

    @EntityGraph(attributePaths = {"transaction"})
    List<FraudCase> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant start, Instant end);

    @EntityGraph(attributePaths = {"transaction", "assignedTo", "assignedBy"})
    @Query("""
            select f from FraudCase f
            where (:bankId is null or f.transaction.bank.id = :bankId)
              and (:branchId is null or f.transaction.branch.id = :branchId)
            order by f.createdAt desc
            """)
    List<FraudCase> search(
            @Param("bankId") Long bankId,
            @Param("branchId") Long branchId
    );

    @Query("""
            select count(f) from FraudCase f
            where f.status = 'CONFIRMED_FRAUD'
              and f.transaction.customerId = :customerId
              and (:bankId is null or f.transaction.bank.id = :bankId)
            """)
    long countConfirmedFraudByCustomerIdAndBankId(
            @Param("customerId") String customerId,
            @Param("bankId") Long bankId);
}
