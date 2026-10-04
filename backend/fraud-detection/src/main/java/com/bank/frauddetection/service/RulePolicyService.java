package com.bank.frauddetection.service;

import com.bank.frauddetection.dto.rules.RulePolicyRequest;
import com.bank.frauddetection.dto.rules.RulePolicyResponse;
import com.bank.frauddetection.entity.RulePolicy;
import com.bank.frauddetection.entity.User;
import com.bank.frauddetection.enums.AuditEventType;
import com.bank.frauddetection.enums.AuditStatus;
import com.bank.frauddetection.enums.RoleType;
import com.bank.frauddetection.exception.BusinessException;
import com.bank.frauddetection.exception.ResourceNotFoundException;
import com.bank.frauddetection.repository.RulePolicyRepository;
import com.bank.frauddetection.repository.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gap 4 — RulePolicy Service.
 * Manages externalized rule thresholds that the RuleEngineService
 * reads at startup. Bank admins can override platform defaults
 * per bank without a redeployment.
 */
@Service
public class RulePolicyService {

    private static final Logger log = LoggerFactory.getLogger(RulePolicyService.class);

    private final RulePolicyRepository repository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public RulePolicyService(RulePolicyRepository repository,
                             UserRepository userRepository,
                             AuditService auditService) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<RulePolicyResponse> listForBank(Long bankId) {
        return repository.findEffectivePolicies(bankId)
                .stream()
                .map(RulePolicyResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RulePolicyResponse> listDefaults() {
        return repository.findByBankIdIsNullAndEnabledTrue()
                .stream()
                .map(RulePolicyResponse::from)
                .toList();
    }

    /**
     * Returns a map of ruleKey → scoreDelta for fast rule engine look-up.
     * Bank-specific overrides replace platform defaults.
     */
    @Transactional(readOnly = true)
    public Map<String, Integer> effectiveScoreMap(Long bankId) {
        return repository.findEffectivePolicies(bankId)
                .stream()
                .collect(Collectors.toMap(
                        RulePolicy::getRuleKey,
                        RulePolicy::getScoreDelta,
                        (override, defaultVal) -> override   // bank override wins
                ));
    }

    @Transactional
    public RulePolicyResponse create(Long bankId, RulePolicyRequest req, String actorUsername) {
        User actor = findUser(actorUsername);
        ensureCanManage(actor, bankId);

        RulePolicy policy = new RulePolicy();
        policy.setBankId(bankId);
        policy.setRuleKey(req.ruleKey());
        policy.setDescription(req.description());
        policy.setScoreDelta(req.scoreDelta());
        policy.setEnabled(req.enabled());
        policy.setCreatedBy(actor.getId());

        RulePolicy saved = repository.save(policy);
        auditService.log(AuditEventType.TRANSACTION_UPDATED, actor, null, bankId,
                "Rule policy created: " + req.ruleKey(), AuditStatus.SUCCESS);
        log.info("RULE_POLICY_CREATED key={} bankId={} by={}", req.ruleKey(), bankId, actorUsername);
        return RulePolicyResponse.from(saved);
    }

    @Transactional
    public RulePolicyResponse update(Long policyId, RulePolicyRequest req, String actorUsername) {
        User actor = findUser(actorUsername);
        RulePolicy policy = repository.findById(policyId)
                .orElseThrow(() -> new ResourceNotFoundException("Rule policy not found: " + policyId));
        ensureCanManage(actor, policy.getBankId());

        policy.setDescription(req.description());
        policy.setScoreDelta(req.scoreDelta());
        policy.setEnabled(req.enabled());

        RulePolicy saved = repository.save(policy);
        auditService.log(AuditEventType.TRANSACTION_UPDATED, actor, null, policy.getBankId(),
                "Rule policy updated: " + req.ruleKey(), AuditStatus.SUCCESS);
        log.info("RULE_POLICY_UPDATED id={} key={} by={}", policyId, req.ruleKey(), actorUsername);
        return RulePolicyResponse.from(saved);
    }

    @Transactional
    public void delete(Long policyId, String actorUsername) {
        User actor = findUser(actorUsername);
        RulePolicy policy = repository.findById(policyId)
                .orElseThrow(() -> new ResourceNotFoundException("Rule policy not found: " + policyId));
        if (policy.getBankId() == null) {
            throw new BusinessException("Platform-wide default policies cannot be deleted.");
        }
        ensureCanManage(actor, policy.getBankId());
        repository.delete(policy);
        log.info("RULE_POLICY_DELETED id={} key={} by={}", policyId, policy.getRuleKey(), actorUsername);
    }

    private void ensureCanManage(User actor, Long bankId) {
        boolean isPlatform = actor.getRoles().stream()
                .anyMatch(r -> r.getName() == RoleType.PLATFORM_ADMIN || r.getName() == RoleType.SUPER_ADMIN);
        if (isPlatform) return;
        boolean isBankAdmin = actor.getRoles().stream()
                .anyMatch(r -> r.getName() == RoleType.BANK_ADMIN);
        if (!isBankAdmin) throw new BusinessException("Insufficient privileges to manage rule policies.");
        if (actor.getBank() == null || !actor.getBank().getId().equals(bankId)) {
            throw new BusinessException("Cannot manage another bank's rule policies.");
        }
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmail(username))
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));
    }
}
