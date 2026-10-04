package com.bank.frauddetection.repository;

import com.bank.frauddetection.entity.Beneficiary;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BeneficiaryRepository extends JpaRepository<Beneficiary, Long> {
    Optional<Beneficiary> findByAccountAccountNumberAndBeneficiaryAccount(String accountNumber, String beneficiaryAccount);

    List<Beneficiary> findByAccountId(Long accountId);

    @Override
    @EntityGraph(attributePaths = {"account", "account.bank", "account.branch"})
    List<Beneficiary> findAll(Sort sort);

    @EntityGraph(attributePaths = {"account", "account.bank", "account.branch"})
    List<Beneficiary> findByAccountBankIdOrderByCreatedAtDesc(Long bankId);

    @EntityGraph(attributePaths = {"account", "account.bank", "account.branch"})
    List<Beneficiary> findByAccountBranchIdOrderByCreatedAtDesc(Long branchId);
}
