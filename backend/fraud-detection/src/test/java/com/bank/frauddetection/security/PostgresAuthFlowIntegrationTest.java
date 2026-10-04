package com.bank.frauddetection.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bank.frauddetection.entity.Role;
import com.bank.frauddetection.entity.User;
import com.bank.frauddetection.enums.PasswordStatus;
import com.bank.frauddetection.enums.RoleType;
import com.bank.frauddetection.enums.UserStatus;
import com.bank.frauddetection.repository.RoleRepository;
import com.bank.frauddetection.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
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
class PostgresAuthFlowIntegrationTest {

    private static final String PASSWORD = "ValidPassword@123";
    private static final String MFA_SECRET = "JBSWY3DPEHPK3PXP";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void mfaChallengeIsPasswordFreeAndCannotBeReplayed() throws Exception {
        createUser("mfa-user", false, true);

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"mfa-user\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaRequired").value(true))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andReturn();

        JsonNode loginBody = objectMapper.readTree(login.getResponse().getContentAsString());
        String challenge = loginBody.path("mfaChallengeToken").asText();
        String request = objectMapper.createObjectNode()
                .put("challengeToken", challenge)
                .put("code", currentTotp(MFA_SECRET))
                .toString();

        mockMvc.perform(post("/api/auth/mfa/complete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaRequired").value(false))
                .andExpect(jsonPath("$.token").isNotEmpty());

        mockMvc.perform(post("/api/auth/mfa/complete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
    }

    @Test
    void temporaryPasswordCannotAccessBusinessEndpoints() throws Exception {
        createUser("temporary-user", true, false);

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"temporary-user\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andReturn();

        String token = objectMapper.readTree(login.getResponse().getContentAsString()).path("token").asText();
        mockMvc.perform(get("/api/dashboard/stats").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
    }

    @Test
    void refreshTokensRotateAndCannotBeReplayed() throws Exception {
        createUser("refresh-user", false, false);

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"refresh-user\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String firstRefreshToken = objectMapper.readTree(login.getResponse().getContentAsString()).path("refreshToken").asText();

        MvcResult refresh = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.createObjectNode().put("refreshToken", firstRefreshToken).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        String rotatedRefreshToken = objectMapper.readTree(refresh.getResponse().getContentAsString()).path("refreshToken").asText();
        org.junit.jupiter.api.Assertions.assertNotEquals(firstRefreshToken, rotatedRefreshToken);

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.createObjectNode().put("refreshToken", firstRefreshToken).toString()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anElapsedAccountLockAllowsLoginAndClearsLockState() throws Exception {
        User user = createUser("unlocked-by-time", false, false);
        user.setStatus(UserStatus.LOCKED);
        user.setAccountLockedUntil(Instant.now().minusSeconds(1));
        userRepository.saveAndFlush(user);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"unlocked-by-time\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        User unlocked = userRepository.findByUsername("unlocked-by-time").orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(UserStatus.ACTIVE, unlocked.getStatus());
        org.junit.jupiter.api.Assertions.assertNull(unlocked.getAccountLockedUntil());
    }

    @Test
    void expiredTemporaryPasswordIsRejected() throws Exception {
        User user = createUser("expired-temporary", true, false);
        user.setTemporaryPasswordExpiresAt(Instant.now().minusSeconds(1));
        userRepository.saveAndFlush(user);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"expired-temporary\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Temporary password expired. Ask your administrator to reset it."));
    }

    private User createUser(String username, boolean temporaryPassword, boolean mfaEnabled) {
        Role role = roleRepository.findByName(RoleType.FRAUD_ANALYST).orElseThrow();
        User user = new User();
        user.setUsername(username);
        user.setEmail(username + "@example.test");
        user.setFullName(username);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setRoles(Set.of(role));
        user.setMustChangePassword(temporaryPassword);
        user.setPasswordStatus(temporaryPassword ? PasswordStatus.TEMPORARY : PasswordStatus.PERMANENT);
        user.setTemporaryPasswordExpiresAt(temporaryPassword ? Instant.now().plusSeconds(3600) : null);
        user.setMfaEnabled(mfaEnabled);
        user.setMfaSecret(mfaEnabled ? MFA_SECRET : null);
        return userRepository.saveAndFlush(user);
    }

    private String currentTotp(String secret) throws Exception {
        byte[] key = base32Decode(secret);
        long counter = Instant.now().getEpochSecond() / 30;
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(key, "HmacSHA1"));
        byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array());
        int offset = hash[hash.length - 1] & 0x0f;
        int binary = ((hash[offset] & 0x7f) << 24)
                | ((hash[offset + 1] & 0xff) << 16)
                | ((hash[offset + 2] & 0xff) << 8)
                | (hash[offset + 3] & 0xff);
        return "%06d".formatted(binary % 1_000_000);
    }

    private byte[] base32Decode(String value) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (char character : value.toUpperCase().toCharArray()) {
            int index = alphabet.indexOf(character);
            if (index < 0) {
                continue;
            }
            buffer = (buffer << 5) | index;
            bits += 5;
            if (bits >= 8) {
                output.write((buffer >> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return output.toByteArray();
    }
}
