package com.bank.frauddetection.repository;

import com.bank.frauddetection.entity.SecurityAlert;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SecurityAlertRepository extends JpaRepository<SecurityAlert, Long> {
    @Override
    @EntityGraph(attributePaths = {"user", "bank", "branch"})
    List<SecurityAlert> findAll(Sort sort);

    @EntityGraph(attributePaths = {"user", "bank", "branch"})
    List<SecurityAlert> findByBankIdOrderByCreatedAtDesc(Long bankId);

    @EntityGraph(attributePaths = {"user", "bank", "branch"})
    List<SecurityAlert> findByBranchIdOrderByCreatedAtDesc(Long branchId);
}
