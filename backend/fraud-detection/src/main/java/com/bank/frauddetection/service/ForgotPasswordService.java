package com.bank.frauddetection.service;

import com.bank.frauddetection.dto.auth.ForgotPasswordRequest;
import com.bank.frauddetection.dto.auth.ForgotPasswordResponse;
import com.bank.frauddetection.dto.auth.ResetPasswordRequest;
import com.bank.frauddetection.entity.PasswordResetToken;
import com.bank.frauddetection.entity.User;
import com.bank.frauddetection.enums.AuditEventType;
import com.bank.frauddetection.enums.AuditStatus;
import com.bank.frauddetection.enums.PasswordStatus;
import com.bank.frauddetection.enums.RoleType;
import com.bank.frauddetection.enums.UserStatus;
import com.bank.frauddetection.exception.BusinessException;
import com.bank.frauddetection.repository.PasswordResetTokenRepository;
import com.bank.frauddetection.repository.UserPasswordHistoryRepository;
import com.bank.frauddetection.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles the two-step forgot-password flow:
 *
 * Step 1 — requestOtp: generates a 6-digit OTP, hashes it (SHA-256),
 *           stores it, and delivers via EMAIL or SMS.
 *
 * Step 2 — resetPassword: verifies OTP hash (constant-time comparison),
 *           validates new password strength, purges history for super admins,
 *           revokes all active sessions, and applies the new password.
 *
 * Security properties:
 *   - Raw OTP never persisted — stored as SHA-256 hash only
 *   - OTP expires in 15 minutes and is single-use
 *   - Same response regardless of whether user exists (prevents enumeration)
 *   - Phone validated as E.164 before SMS attempt
 *   - Rate limiting handled by RateLimitFilter at HTTP layer
 */
@Service
public class ForgotPasswordService {

    private static final Logger log = LoggerFactory.getLogger(ForgotPasswordService.class);
    private static final int OTP_EXPIRY_MINUTES = 15;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String SAFE_RESPONSE =
            "If that account exists, a reset code has been sent. Check your email or SMS.";

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final UserPasswordHistoryRepository passwordHistoryRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicyService passwordPolicyService;
    private final EmailService emailService;
    private final SmsService smsService;
    private final AuditService auditService;
    private final UserSessionService userSessionService;

    public ForgotPasswordService(
            UserRepository userRepository,
            PasswordResetTokenRepository tokenRepository,
            UserPasswordHistoryRepository passwordHistoryRepository,
            PasswordEncoder passwordEncoder,
            PasswordPolicyService passwordPolicyService,
            EmailService emailService,
            SmsService smsService,
            AuditService auditService,
            UserSessionService userSessionService
    ) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordHistoryRepository = passwordHistoryRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicyService = passwordPolicyService;
        this.emailService = emailService;
        this.smsService = smsService;
        this.auditService = auditService;
        this.userSessionService = userSessionService;
    }

    /**
     * Step 1: Generate and deliver OTP.
     * Always returns the same message regardless of whether the user exists.
     */
    @Transactional
    public ForgotPasswordResponse requestOtp(ForgotPasswordRequest request) {
        String identifier = request.identifier().trim().toLowerCase();
        PasswordResetToken.Channel channel = PasswordResetToken.Channel.valueOf(request.channel().toUpperCase());

        Optional<User> userOpt = userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmail(identifier));

        if (userOpt.isEmpty()) {
            log.debug("FORGOT_PASSWORD unknown identifier={}", identifier);
            return new ForgotPasswordResponse(SAFE_RESPONSE);
        }

        User user = userOpt.get();

        // Validate channel capability
        if (channel == PasswordResetToken.Channel.SMS) {
            if (user.getPhone() == null || user.getPhone().isBlank()) {
                log.warn("FORGOT_PASSWORD SMS requested but no phone for user={}", user.getUsername());
                return new ForgotPasswordResponse(SAFE_RESPONSE);
            }
            if (!SmsService.isValidE164(user.getPhone())) {
                log.warn("FORGOT_PASSWORD invalid E.164 phone for user={}", user.getUsername());
                return new ForgotPasswordResponse(SAFE_RESPONSE);
            }
        }

        // Invalidate any previous unused tokens for this user
        tokenRepository.deleteByUserId(user.getId());

        // Generate 6-digit OTP — store only the hash
        String otp = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        String tokenHash = hash(otp);

        PasswordResetToken token = new PasswordResetToken();
        token.setUser(user);
        token.setTokenHash(tokenHash);
        token.setChannel(channel);
        token.setExpiresAt(Instant.now().plusSeconds(OTP_EXPIRY_MINUTES * 60L));
        tokenRepository.save(token);

        // Deliver OTP via chosen channel
        if (channel == PasswordResetToken.Channel.EMAIL) {
            emailService.sendPasswordResetOtp(user.getEmail(), otp);
        } else {
            smsService.sendPasswordResetOtp(user.getPhone(), otp);
        }

        auditService.log(AuditEventType.PASSWORD_RESET_REQUESTED, user, user,
                user.getBank() == null ? null : user.getBank().getId(),
                "Password reset OTP sent via " + channel, AuditStatus.SUCCESS);

        log.info("FORGOT_PASSWORD OTP issued user={} channel={}", user.getUsername(), channel);
        return new ForgotPasswordResponse(SAFE_RESPONSE);
    }

    /**
     * Step 2: Verify OTP and apply new password.
     */
    @Transactional
    public ForgotPasswordResponse resetPassword(ResetPasswordRequest request) {
        String identifier = request.identifier().trim().toLowerCase();

        Optional<User> userOpt = userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmail(identifier));

        if (userOpt.isEmpty()) {
            log.warn("FORGOT_PASSWORD reset attempt for unknown identifier={}", identifier);
            return new ForgotPasswordResponse("Invalid or expired reset code.");
        }

        User user = userOpt.get();
        Long bankId = user.getBank() == null ? null : user.getBank().getId();

        // Find the latest unused, unexpired token for this user
        Optional<PasswordResetToken> tokenOpt = tokenRepository.findByUserId(user.getId())
                .stream()
                .filter(t -> !t.isUsed() && !t.isExpired())
                .findFirst();

        if (tokenOpt.isEmpty()) {
            auditService.log(AuditEventType.PASSWORD_RESET_FAILED, user, user, bankId,
                    "Password reset failed: no valid token", AuditStatus.FAILURE);
            return new ForgotPasswordResponse("Invalid or expired reset code.");
        }

        PasswordResetToken token = tokenOpt.get();

        // Constant-time hash comparison prevents timing attacks
        String submittedHash = hash(request.code().trim());
        if (!MessageDigest.isEqual(
                token.getTokenHash().getBytes(StandardCharsets.US_ASCII),
                submittedHash.getBytes(StandardCharsets.US_ASCII))) {
            auditService.log(AuditEventType.PASSWORD_RESET_FAILED, user, user, bankId,
                    "Password reset failed: wrong OTP", AuditStatus.FAILURE);
            return new ForgotPasswordResponse("Invalid or expired reset code.");
        }

        // Validate new password strength
        try {
            passwordPolicyService.validateStrength(request.newPassword());
        } catch (BusinessException e) {
            return new ForgotPasswordResponse(e.getMessage());
        }

        // For SUPER_ADMIN / PLATFORM_ADMIN: purge ALL password history before reset
        boolean isSuperAdmin = user.getRoles().stream()
                .anyMatch(r -> r.getName() == RoleType.SUPER_ADMIN || r.getName() == RoleType.PLATFORM_ADMIN);
        if (isSuperAdmin) {
            passwordHistoryRepository.deleteAll(
                    passwordHistoryRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
            );
            log.info("SUPERADMIN_PASSWORD_HISTORY_PURGED user={}", user.getUsername());
        }

        // Apply new password
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordStatus(PasswordStatus.PERMANENT);
        user.setMustChangePassword(false);
        user.setTemporaryPasswordExpiresAt(null);
        user.setFailedLoginAttempts(0);
        user.setAccountLockedUntil(null);
        user.setStatus(UserStatus.ACTIVE);
        userRepository.save(user);

        // Mark token used (single-use enforcement)
        token.setUsed(true);
        tokenRepository.save(token);

        // Revoke all active sessions — force re-login with new password
        try {
            userSessionService.revokeOtherSessions(user, null);
        } catch (Exception e) {
            log.warn("FORGOT_PASSWORD session revocation failed for user={}: {}", user.getUsername(), e.getMessage());
        }

        auditService.log(AuditEventType.PASSWORD_RESET_COMPLETED, user, user, bankId,
                "Password reset completed via " + token.getChannel(), AuditStatus.SUCCESS);

        log.info("FORGOT_PASSWORD reset completed user={}", user.getUsername());
        return new ForgotPasswordResponse("Password has been reset successfully. You can now sign in.");
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))
            );
        } catch (Exception e) {
            throw new IllegalStateException("Failed to hash OTP", e);
        }
    }
}
