package com.bank.frauddetection.security;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final ObjectMapper objectMapper;
    private final String secret;
    private final long ttlSeconds;
    private final long mfaChallengeTtlSeconds;

    public JwtService(
            ObjectMapper objectMapper,
            @Value("${app.security.jwt-secret}") String secret,
            @Value("${app.security.jwt-ttl-seconds:900}") long ttlSeconds,
            @Value("${app.security.mfa-challenge-ttl-seconds:300}") long mfaChallengeTtlSeconds
    ) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("JWT secret must contain at least 32 bytes");
        }
        this.objectMapper = objectMapper;
        this.secret = secret;
        this.ttlSeconds = ttlSeconds;
        this.mfaChallengeTtlSeconds = mfaChallengeTtlSeconds;
    }

    public String generateToken(UserDetails userDetails) {
        return generateToken(userDetails, null);
    }

    public String generateToken(UserDetails userDetails, Long sessionId) {
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("roles", userDetails.getAuthorities().stream().map(Object::toString).toList());
        if (sessionId != null) {
            claims.put("sid", sessionId);
        }
        return generateToken(userDetails.getUsername(), "access", ttlSeconds, claims);
    }

    public String generateMfaChallengeToken(String username) {
        return generateToken(username, "mfa", mfaChallengeTtlSeconds, Map.of("jti", UUID.randomUUID().toString()));
    }

    private String generateToken(String subject, String purpose, long lifetimeSeconds, Map<String, Object> additionalClaims) {
        try {
            Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("sub", subject);
            payload.put("purpose", purpose);
            payload.put("iat", Instant.now().getEpochSecond());
            payload.put("exp", Instant.now().plusSeconds(lifetimeSeconds).getEpochSecond());
            payload.putAll(additionalClaims);

            String encodedHeader = encode(objectMapper.writeValueAsBytes(header));
            String encodedPayload = encode(objectMapper.writeValueAsBytes(payload));
            String unsignedToken = encodedHeader + "." + encodedPayload;
            return unsignedToken + "." + sign(unsignedToken);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to generate JWT token", ex);
        }
    }

    public String extractUsername(String token) {
        return claims(token, "access").get("sub").toString();
    }

    public String extractMfaChallengeUsername(String token) {
        return claims(token, "mfa").get("sub").toString();
    }

    public Instant expiresAt(String token) {
        Number exp = (Number) claims(token, "access").get("exp");
        return Instant.ofEpochSecond(exp.longValue());
    }

    public Long extractSessionId(String token) {
        Object sid = claims(token, "access").get("sid");
        if (sid instanceof Number number) {
            return number.longValue();
        }
        if (sid instanceof String value && !value.isBlank()) {
            return Long.parseLong(value);
        }
        return null;
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        String username = extractUsername(token);
        return username.equals(userDetails.getUsername())
                && userDetails.isEnabled()
                && userDetails.isAccountNonLocked()
                && userDetails.isAccountNonExpired()
                && userDetails.isCredentialsNonExpired();
    }

    public Instant expiresAtFromNow() {
        return Instant.now().plusSeconds(ttlSeconds);
    }

    public Instant mfaChallengeExpiresAtFromNow() {
        return Instant.now().plusSeconds(mfaChallengeTtlSeconds);
    }

    private Map<String, Object> claims(String token, String expectedPurpose) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                throw new IllegalArgumentException("Malformed JWT token");
            }
            Map<String, Object> header = objectMapper.readValue(
                    Base64.getUrlDecoder().decode(parts[0]),
                    new TypeReference<>() {
                    }
            );
            if (!"HS256".equals(header.get("alg")) || !"JWT".equals(header.get("typ"))) {
                throw new IllegalArgumentException("Unsupported JWT header");
            }
            if (!signatureValid(parts)) {
                throw new IllegalArgumentException("Invalid JWT signature");
            }
            byte[] payload = Base64.getUrlDecoder().decode(parts[1]);
            Map<String, Object> claims = objectMapper.readValue(payload, new TypeReference<>() {
            });
            if (!expectedPurpose.equals(claims.get("purpose"))) {
                throw new IllegalArgumentException("Invalid JWT purpose");
            }
            Object subject = claims.get("sub");
            Object expiration = claims.get("exp");
            if (!(subject instanceof String value) || value.isBlank() || !(expiration instanceof Number number)) {
                throw new IllegalArgumentException("JWT is missing required claims");
            }
            if (!Instant.ofEpochSecond(number.longValue()).isAfter(Instant.now())) {
                throw new IllegalArgumentException("JWT has expired");
            }
            return claims;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid JWT token", ex);
        }
    }

    private boolean signatureValid(String[] parts) {
        String unsignedToken = parts[0] + "." + parts[1];
        byte[] expected = sign(unsignedToken).getBytes(StandardCharsets.US_ASCII);
        byte[] actual = parts[2].getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, actual);
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return encode(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to sign JWT token", ex);
        }
    }

    private String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
