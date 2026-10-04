package com.bank.frauddetection.repository;

import com.bank.frauddetection.entity.ContextRiskResult;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContextRiskResultRepository extends JpaRepository<ContextRiskResult, Long> {
    Optional<ContextRiskResult> findTopByTransactionIdOrderByCreatedAtDesc(Long transactionId);
}
