package com.bank.frauddetection.repository;

import com.bank.frauddetection.entity.RulePolicy;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RulePolicyRepository extends JpaRepository<RulePolicy, Long> {

    /**
     * Returns effective policies for a bank: bank-specific override if present,
     * otherwise the platform-wide default (bank_id IS NULL).
     */
    @Query("""
            SELECT r FROM RulePolicy r
            WHERE (r.bankId = :bankId OR r.bankId IS NULL)
              AND r.enabled = true
            ORDER BY r.bankId NULLS LAST
            """)
    List<RulePolicy> findEffectivePolicies(@Param("bankId") Long bankId);

    /** All platform-wide defaults. */
    List<RulePolicy> findByBankIdIsNullAndEnabledTrue();

    /** All policies for a specific bank (overrides only). */
    List<RulePolicy> findByBankIdAndEnabledTrue(Long bankId);

    Optional<RulePolicy> findByBankIdIsNullAndRuleKey(String ruleKey);

    Optional<RulePolicy> findByBankIdAndRuleKey(Long bankId, String ruleKey);
}
