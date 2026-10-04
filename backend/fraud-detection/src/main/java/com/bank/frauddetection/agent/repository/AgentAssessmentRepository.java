package com.bank.frauddetection.agent.repository;

import com.bank.frauddetection.agent.entity.AgentAssessment;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgentAssessmentRepository extends JpaRepository<AgentAssessment, Long> {

    Optional<AgentAssessment> findTopByTransactionIdOrderByCreatedAtDesc(Long transactionId);
}
