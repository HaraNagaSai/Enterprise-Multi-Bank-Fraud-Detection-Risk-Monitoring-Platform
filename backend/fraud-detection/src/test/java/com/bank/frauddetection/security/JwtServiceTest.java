package com.bank.frauddetection.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

class JwtServiceTest {

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(
                new ObjectMapper(),
                "unit-test-secret-with-at-least-thirty-two-bytes",
                900,
                300
        );
    }

    @Test
    void accessTokenCarriesVerifiedSubjectAndSession() {
        UserDetails user = User.withUsername("analyst").password("ignored").roles("FRAUD_ANALYST").build();

        String token = jwtService.generateToken(user, 42L);

        assertEquals("analyst", jwtService.extractUsername(token));
        assertEquals(42L, jwtService.extractSessionId(token));
    }

    @Test
    void mfaChallengeCannotBeUsedAsAccessToken() {
        String challenge = jwtService.generateMfaChallengeToken("analyst");

        assertEquals("analyst", jwtService.extractMfaChallengeUsername(challenge));
        assertThrows(IllegalArgumentException.class, () -> jwtService.extractUsername(challenge));
    }

    @Test
    void tamperedTokenIsRejected() {
        UserDetails user = User.withUsername("analyst").password("ignored").roles("FRAUD_ANALYST").build();
        String token = jwtService.generateToken(user, 42L);
        String tampered = token.substring(0, token.length() - 1) + (token.endsWith("a") ? "b" : "a");

        assertThrows(IllegalArgumentException.class, () -> jwtService.extractUsername(tampered));
    }

    @Test
    void weakSigningSecretIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new JwtService(new ObjectMapper(), "too-short", 900, 300));
    }
}
