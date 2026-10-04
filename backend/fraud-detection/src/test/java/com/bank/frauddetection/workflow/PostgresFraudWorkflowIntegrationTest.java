package com.bank.frauddetection.workflow;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bank.frauddetection.entity.Role;
import com.bank.frauddetection.entity.User;
import com.bank.frauddetection.enums.RoleType;
import com.bank.frauddetection.repository.RoleRepository;
import com.bank.frauddetection.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_INTEGRATION_TESTS", matches = "true")
class PostgresFraudWorkflowIntegrationTest {

    private static final String PASSWORD = "WorkflowPassword@123";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void authenticatedWorkflowPersistsFraudDecisionAndMonitoringViews() throws Exception {
        createPlatformUser();
        String token = login();

        long bankId = id(postJson("/api/banks", token, objectMapper.createObjectNode()
                .put("code", "WF-BANK")
                .put("name", "Workflow Bank")
                .put("swiftCode", "WFBANK01")
                .put("licenseNumber", "WF-LICENSE-01")
                .put("contactEmail", "operations@workflow.test")));

        long branchId = id(postJson("/api/branches", token, objectMapper.createObjectNode()
                .put("bankId", bankId)
                .put("code", "WF-BRANCH")
                .put("name", "Workflow Branch")
                .put("ifscCode", "WFBANK00001")
                .put("city", "Pune")));

        ObjectNode bankAdminRequest = objectMapper.createObjectNode()
                .put("username", "workflow-bank-admin")
                .put("email", "workflow-bank-admin@example.test")
                .put("password", "IgnoredPassword@123")
                .put("fullName", "Workflow Bank Admin")
                .put("bankId", bankId)
                .put("enabled", true);
        bankAdminRequest.putArray("roles").add("BANK_ADMIN");
        JsonNode bankAdmin = postJson("/api/users/bank-admins", token, bankAdminRequest);
        long bankAdminId = bankAdmin.path("user").path("id").asLong();
        org.junit.jupiter.api.Assertions.assertFalse(bankAdmin.path("temporaryPassword").asText().isBlank());
        org.junit.jupiter.api.Assertions.assertFalse(bankAdmin.path("user").has("password"));

        JsonNode resetCredential = postJson("/api/users/" + bankAdminId + "/reset-password", token, null);
        org.junit.jupiter.api.Assertions.assertFalse(resetCredential.path("temporaryPassword").asText().isBlank());

        postJson("/api/customers", token, objectMapper.createObjectNode()
                .put("customerId", "WF-CUSTOMER")
                .put("bankId", bankId)
                .put("branchId", branchId)
                .put("customerType", "NEW_CUSTOMER")
                .put("fullName", "Workflow Customer")
                .put("email", "customer@workflow.test"));

        postJson("/api/accounts", token, objectMapper.createObjectNode()
                .put("customerId", "WF-CUSTOMER")
                .put("accountNumber", "WF-SOURCE-001")
                .put("accountType", "INDIVIDUAL")
                .put("balance", 2_000_000)
                .put("currency", "INR")
                .put("branchId", branchId));
        postJson("/api/accounts", token, objectMapper.createObjectNode()
                .put("customerId", "WF-CUSTOMER")
                .put("accountNumber", "WF-DEST-001")
                .put("accountType", "INDIVIDUAL")
                .put("balance", 100)
                .put("currency", "INR")
                .put("branchId", branchId));

        JsonNode transaction = postJson("/api/transactions", token, objectMapper.createObjectNode()
                .put("customerId", "WF-CUSTOMER")
                .put("sourceAccount", "WF-SOURCE-001")
                .put("destinationAccount", "WF-DEST-001")
                .put("amount", 1_000_000)
                .put("currency", "INR")
                .put("channel", "UPI")
                .put("merchantCategory", "TRANSFER")
                .put("country", "IN")
                .put("accountType", "INDIVIDUAL")
                .put("customerType", "NEW_CUSTOMER")
                .put("beneficiaryTrusted", false)
                .put("knownDevice", false)
                .put("knownLocation", false)
                .put("transactionHour", 2)
                .put("dailyTransactionPattern", "UNUSUAL")
                .put("type", "TRANSFER")
                .put("oldbalanceOrg", 2_000_000)
                .put("newbalanceOrig", 2_000_000)
                .put("oldbalanceDest", 100)
                .put("newbalanceDest", 100)
                .put("bankId", bankId)
                .put("branchId", branchId));
        long transactionId = transaction.path("id").asLong();
        org.junit.jupiter.api.Assertions.assertEquals("BLOCKED", transaction.path("status").asText());
        org.junit.jupiter.api.Assertions.assertEquals("BLOCK", transaction.path("fraudDecision").asText());
        org.junit.jupiter.api.Assertions.assertTrue(transaction.path("riskScore").asInt() >= 71);

        getAuthorized("/api/fraud/score/" + transactionId, token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decision").value("BLOCK"));
        getAuthorized("/api/fraud/cases", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].transactionId").value(transactionId));
        getAuthorized("/api/alerts", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].transactionId").value(transactionId));
        getAuthorized("/api/transactions", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(transactionId));
        getAuthorized("/api/dashboard/stats", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTransactions").value(1))
                .andExpect(jsonPath("$.blockedTransactions").value(1));
        getAuthorized("/api/audit-logs", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isNotEmpty());
    }

    private void createPlatformUser() {
        Role role = roleRepository.findByName(RoleType.PLATFORM_ADMIN).orElseThrow();
        User user = new User();
        user.setUsername("workflow-platform");
        user.setEmail("workflow-platform@example.test");
        user.setFullName("Workflow Platform Admin");
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setRoles(Set.of(role));
        userRepository.saveAndFlush(user);
    }

    private String login() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"workflow-platform\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("token").asText();
    }

    private JsonNode postJson(String path, String token, JsonNode body) throws Exception {
        var request = post(path).header("Authorization", "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(body));
        }
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().is2xxSuccessful())
                .andReturn();
        return result.getResponse().getContentAsString().isBlank()
                ? objectMapper.createObjectNode()
                : objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private long id(JsonNode response) {
        long id = response.path("id").asLong();
        org.junit.jupiter.api.Assertions.assertTrue(id > 0);
        return id;
    }

    private org.springframework.test.web.servlet.ResultActions getAuthorized(String path, String token) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + token));
    }
}
