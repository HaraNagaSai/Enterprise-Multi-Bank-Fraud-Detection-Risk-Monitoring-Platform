package com.bank.frauddetection.agent.repository;

import com.bank.frauddetection.agent.entity.AlertPrioritizationResult;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertPrioritizationResultRepository extends JpaRepository<AlertPrioritizationResult, Long> {

    Optional<AlertPrioritizationResult> findTopByAlertIdOrderByCreatedAtDesc(Long alertId);

    @Query("""
            select r from AlertPrioritizationResult r
            where (:bankId is null or r.bankId = :bankId)
            order by r.priorityScore desc, r.createdAt desc
            """)
    List<AlertPrioritizationResult> findLatestByBankIdOrderByPriorityScore(@Param("bankId") Long bankId);
}
