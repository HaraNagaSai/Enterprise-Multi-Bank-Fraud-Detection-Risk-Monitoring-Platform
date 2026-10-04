package com.bank.frauddetection.repository;

import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.enums.RiskLevel;
import com.bank.frauddetection.enums.TransactionStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

    Optional<Transaction> findByReference(String reference);

    @EntityGraph(attributePaths = {"bank", "branch"})
    List<Transaction> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant start, Instant end);

    @EntityGraph(attributePaths = {"bank", "branch"})
    List<Transaction> findAll(Specification<Transaction> specification, Sort sort);

    @Query("""
            select count(t) from Transaction t
            where t.customerId = :customerId
              and (:bankId is null or t.bank.id = :bankId)
              and t.createdAt >= :since
            """)
    long countByCustomerIdAndBankIdAndCreatedAtAfter(
            @Param("customerId") String customerId,
            @Param("bankId") Long bankId,
            @Param("since") Instant since);

    default List<Transaction> search(
            String customerId,
            TransactionStatus status,
            RiskLevel riskLevel,
            Long bankId,
            Long branchId,
            Instant fromDate,
            Instant toDate
    ) {
        Specification<Transaction> specification = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (customerId != null) {
                predicates.add(builder.equal(root.get("customerId"), customerId));
            }
            if (status != null) {
                predicates.add(builder.equal(root.get("status"), status));
            }
            if (riskLevel != null) {
                predicates.add(builder.equal(root.get("riskLevel"), riskLevel));
            }
            if (bankId != null) {
                predicates.add(builder.equal(root.get("bank").get("id"), bankId));
            }
            if (branchId != null) {
                predicates.add(builder.equal(root.get("branch").get("id"), branchId));
            }
            if (fromDate != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("createdAt"), fromDate));
            }
            if (toDate != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("createdAt"), toDate));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        return findAll(specification, Sort.by(Sort.Direction.DESC, "createdAt"));
    }
}
