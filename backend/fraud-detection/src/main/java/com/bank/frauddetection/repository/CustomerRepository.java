package com.bank.frauddetection.repository;

import com.bank.frauddetection.entity.Customer;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
    boolean existsByCustomerId(String customerId);

    Optional<Customer> findByCustomerId(String customerId);

    @Override
    @EntityGraph(attributePaths = {"bank", "branch"})
    List<Customer> findAll(Sort sort);

    @EntityGraph(attributePaths = {"bank", "branch"})
    List<Customer> findByBankIdOrderByCreatedAtDesc(Long bankId);

    @EntityGraph(attributePaths = {"bank", "branch"})
    List<Customer> findByBranchIdOrderByCreatedAtDesc(Long branchId);
}
