package com.bank.frauddetection.repository;

import com.bank.frauddetection.entity.Account;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {
    boolean existsByAccountNumber(String accountNumber);

    Optional<Account> findByAccountNumber(String accountNumber);

    @Override
    @EntityGraph(attributePaths = {"customer", "bank", "branch"})
    List<Account> findAll(Sort sort);

    @EntityGraph(attributePaths = {"customer", "bank", "branch"})
    List<Account> findByBankIdOrderByCreatedAtDesc(Long bankId);

    @EntityGraph(attributePaths = {"customer", "bank", "branch"})
    List<Account> findByBranchIdOrderByCreatedAtDesc(Long branchId);
}
