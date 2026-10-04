package com.bank.frauddetection.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Externalized rule threshold/policy.
 * bank_id = NULL  →  platform-wide default applies to all banks.
 * bank_id = X     →  bank-specific override for that bank.
 */
@Entity
@Table(name = "rule_policies",
       uniqueConstraints = @UniqueConstraint(columnNames = {"bank_id", "rule_key"}))
public class RulePolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** NULL = platform default; non-null = bank-specific override. */
    private Long bankId;

    @Column(nullable = false, length = 80)
    private String ruleKey;

    @Column(nullable = false, length = 240)
    private String description;

    /** Score delta applied to the transaction risk score when this rule fires. */
    @Column(nullable = false)
    private int scoreDelta;

    @Column(nullable = false)
    private boolean enabled = true;

    private Long createdBy;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void onUpdate() { this.updatedAt = Instant.now(); }

    // ── getters / setters ───────────────────────────────────────────────────

    public Long getId() { return id; }

    public Long getBankId() { return bankId; }
    public void setBankId(Long bankId) { this.bankId = bankId; }

    public String getRuleKey() { return ruleKey; }
    public void setRuleKey(String ruleKey) { this.ruleKey = ruleKey; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public int getScoreDelta() { return scoreDelta; }
    public void setScoreDelta(int scoreDelta) { this.scoreDelta = scoreDelta; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
