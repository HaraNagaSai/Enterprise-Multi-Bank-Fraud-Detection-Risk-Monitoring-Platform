package com.bank.frauddetection.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bank.frauddetection.dto.security.SecurityAlertCreateRequest;
import com.bank.frauddetection.dto.transaction.TransactionSummaryResponse;
import com.bank.frauddetection.entity.Bank;
import com.bank.frauddetection.entity.Branch;
import com.bank.frauddetection.entity.Role;
import com.bank.frauddetection.entity.Transaction;
import com.bank.frauddetection.entity.User;
import com.bank.frauddetection.enums.RoleType;
import com.bank.frauddetection.enums.RiskLevel;
import com.bank.frauddetection.enums.SecurityIncidentType;
import com.bank.frauddetection.exception.BusinessException;
import com.bank.frauddetection.repository.BankRepository;
import com.bank.frauddetection.repository.BranchRepository;
import com.bank.frauddetection.repository.RoleRepository;
import com.bank.frauddetection.repository.TransactionRepository;
import com.bank.frauddetection.repository.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_INTEGRATION_TESTS", matches = "true")
class PostgresTenantIsolationIntegrationTest {

    @Autowired private BankRepository bankRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private TransactionService transactionService;
    @Autowired private SecurityIncidentService securityIncidentService;

    @Test
    void bankAndBranchScopesCannotReadOtherTenantTransactions() {
        Bank bankA = createBank("TEST-A");
        Bank bankB = createBank("TEST-B");
        Branch branchA1 = createBranch(bankA, "A1");
        Branch branchA2 = createBranch(bankA, "A2");
        Branch branchB1 = createBranch(bankB, "B1");

        createUser("branch-analyst", RoleType.FRAUD_ANALYST, bankA, branchA1);
        createUser("bank-admin", RoleType.BANK_ADMIN, bankA, null);
        createUser("platform-admin", RoleType.PLATFORM_ADMIN, null, null);
        User otherBankUser = createUser("other-bank-user", RoleType.RISK_OFFICER, bankB, branchB1);

        createTransaction("TX-A1", bankA, branchA1);
        createTransaction("TX-A2", bankA, branchA2);
        createTransaction("TX-B1", bankB, branchB1);
        transactionRepository.flush();

        assertReferences(transactionService.search(null, null, null, null, null, null, null, "branch-analyst"), "TX-A1");
        assertReferences(transactionService.search(null, null, null, null, null, null, null, "bank-admin"), "TX-A1", "TX-A2");
        assertReferences(transactionService.search(null, null, null, null, null, null, null, "platform-admin"), "TX-A1", "TX-A2", "TX-B1");

        SecurityAlertCreateRequest crossTenantIncident = new SecurityAlertCreateRequest(
                SecurityIncidentType.PRIVILEGE_ESCALATION,
                RiskLevel.HIGH,
                "Cross-tenant incident must be rejected",
                otherBankUser.getId(),
                null,
                null
        );
        assertThrows(BusinessException.class, () -> securityIncidentService.create(crossTenantIncident, "bank-admin"));
    }

    private Bank createBank(String code) {
        Bank bank = new Bank();
        bank.setCode(code);
        bank.setName(code);
        return bankRepository.saveAndFlush(bank);
    }

    private Branch createBranch(Bank bank, String code) {
        Branch branch = new Branch();
        branch.setBank(bank);
        branch.setCode(code);
        branch.setName(code);
        return branchRepository.saveAndFlush(branch);
    }

    private User createUser(String username, RoleType roleType, Bank bank, Branch branch) {
        Role role = roleRepository.findByName(roleType).orElseThrow();
        User user = new User();
        user.setUsername(username);
        user.setEmail(username + "@example.test");
        user.setFullName(username);
        user.setPasswordHash("not-used-by-this-test");
        user.setBank(bank);
        user.setBranch(branch);
        user.setRoles(Set.of(role));
        return userRepository.saveAndFlush(user);
    }

    private void createTransaction(String reference, Bank bank, Branch branch) {
        Transaction transaction = new Transaction();
        transaction.setReference(reference);
        transaction.setCustomerId("CUSTOMER-" + reference);
        transaction.setSourceAccount("SOURCE-" + reference);
        transaction.setDestinationAccount("DESTINATION-" + reference);
        transaction.setAmount(new BigDecimal("100.00"));
        transaction.setCurrency("INR");
        transaction.setChannel("TEST");
        transaction.setBank(bank);
        transaction.setBranch(branch);
        transactionRepository.save(transaction);
    }

    private void assertReferences(List<TransactionSummaryResponse> transactions, String... expected) {
        assertEquals(Set.of(expected), transactions.stream().map(TransactionSummaryResponse::reference).collect(java.util.stream.Collectors.toSet()));
    }
}
