package com.bank.frauddetection.service;

import com.bank.frauddetection.dto.auth.AuthResponse;
import com.bank.frauddetection.dto.auth.ChangePasswordRequest;
import com.bank.frauddetection.dto.auth.LoginRequest;
import com.bank.frauddetection.dto.auth.MfaSetupResponse;
import com.bank.frauddetection.dto.auth.MfaLoginRequest;
import com.bank.frauddetection.dto.auth.MfaVerifyRequest;
import com.bank.frauddetection.dto.auth.ProfileResponse;
import com.bank.frauddetection.dto.auth.ProfileUpdateRequest;
import com.bank.frauddetection.dto.auth.RefreshTokenRequest;
import com.bank.frauddetection.dto.auth.UserSessionResponse;
import com.bank.frauddetection.dto.auth.UserPreferencesResponse;
import com.bank.frauddetection.dto.auth.UserPreferencesUpdateRequest;
import com.bank.frauddetection.entity.Role;
import com.bank.frauddetection.entity.User;
import com.bank.frauddetection.entity.UserSession;
import com.bank.frauddetection.enums.AuditEventType;
import com.bank.frauddetection.enums.AuditStatus;
import com.bank.frauddetection.enums.PasswordStatus;
import com.bank.frauddetection.enums.RiskLevel;
import com.bank.frauddetection.enums.SecurityIncidentType;
import com.bank.frauddetection.enums.UserStatus;
import com.bank.frauddetection.exception.BusinessException;
import com.bank.frauddetection.exception.UnauthorizedException;
import com.bank.frauddetection.repository.UserRepository;
import com.bank.frauddetection.security.JwtService;
import java.util.List;
import java.util.stream.Collectors;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String DUMMY_PASSWORD_HASH = "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final TotpService totpService;
    private final PasswordPolicyService passwordPolicyService;
    private final UserSessionService userSessionService;
    private final SecurityIncidentService securityIncidentService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            UserDetailsService userDetailsService,
            JwtService jwtService,
            AuditService auditService,
            TotpService totpService,
            PasswordPolicyService passwordPolicyService,
            UserSessionService userSessionService,
            SecurityIncidentService securityIncidentService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.userDetailsService = userDetailsService;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.totpService = totpService;
        this.passwordPolicyService = passwordPolicyService;
        this.userSessionService = userSessionService;
        this.securityIncidentService = securityIncidentService;
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        return login(request, null, null, null);
    }

    @Transactional
    public AuthResponse login(LoginRequest request, String deviceId, String userAgent, String ipAddress) {
        String identifier = request.username().trim().toLowerCase();
        User user = userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmail(identifier))
                .orElse(null);
        if (user == null) {
            passwordEncoder.matches(request.password(), DUMMY_PASSWORD_HASH);
            throw new BadCredentialsException("Invalid username or password");
        }

        if (user.getPasswordStatus() == PasswordStatus.TEMPORARY) {
            auditService.log(AuditEventType.FIRST_LOGIN_ATTEMPT, user, user, bankId(user), "Temporary credential login attempt", AuditStatus.SUCCESS);
            if (user.getTemporaryPasswordExpiresAt() != null && user.getTemporaryPasswordExpiresAt().isBefore(Instant.now())) {
                user.setPasswordStatus(PasswordStatus.EXPIRED);
                userRepository.save(user);
                auditService.log(AuditEventType.TEMP_PASSWORD_EXPIRED, user, user, bankId(user), "Temporary password expired", AuditStatus.FAILURE);
                throw new BusinessException("Temporary password expired. Ask your administrator to reset it.");
            }
        }

        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(identifier, request.password()));
        } catch (RuntimeException ex) {
            user.setFailedLoginAttempts(user.getFailedLoginAttempts() + 1);
            if (user.getFailedLoginAttempts() >= 5) {
                user.setStatus(UserStatus.LOCKED);
                user.setAccountLockedUntil(Instant.now().plusSeconds(900));
                auditService.log(AuditEventType.ACCOUNT_LOCKED, user, user, bankId(user), "Account locked after failed login attempts", AuditStatus.FAILURE);
                securityIncidentService.recordForUser(user, SecurityIncidentType.MULTIPLE_FAILED_LOGINS, RiskLevel.HIGH, "Account locked after repeated failed password attempts");
            }
            userRepository.save(user);
            auditService.log(AuditEventType.LOGIN_FAILED, user, user, bankId(user), "Login failed", AuditStatus.FAILURE);
            throw ex;
        }

        if (user.isMfaEnabled()) {
            String challengeToken = jwtService.generateMfaChallengeToken(user.getUsername());
            user.setMfaChallengeHash(hash(challengeToken));
            user.setMfaChallengeExpiresAt(jwtService.mfaChallengeExpiresAtFromNow());
            userRepository.save(user);
            auditService.log(AuditEventType.MFA_CHALLENGE_REQUIRED, user, user, bankId(user), "MFA code required after password verification", AuditStatus.SUCCESS);
            return toAuthResponse(null, user, true, null, null, challengeToken);
        }

        return completeLogin(user, deviceId, userAgent, ipAddress);
    }

    @Transactional
    public AuthResponse completeMfa(MfaLoginRequest request, String deviceId, String userAgent, String ipAddress) {
        final String username;
        try {
            username = jwtService.extractMfaChallengeUsername(request.challengeToken());
        } catch (IllegalArgumentException ex) {
            throw new UnauthorizedException("MFA challenge is invalid or expired");
        }

        User user = findUser(username);
        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getUsername());
        if (!user.isMfaEnabled()
                || !userDetails.isEnabled()
                || !userDetails.isAccountNonLocked()
                || user.getMfaChallengeExpiresAt() == null
                || !user.getMfaChallengeExpiresAt().isAfter(Instant.now())
                || !constantTimeEquals(user.getMfaChallengeHash(), hash(request.challengeToken()))) {
            throw new UnauthorizedException("MFA challenge is invalid or expired");
        }
        if (!totpService.verify(user.getMfaSecret(), request.code())) {
            recordMfaFailure(user);
            throw new UnauthorizedException("Invalid MFA code");
        }
        return completeLogin(user, deviceId, userAgent, ipAddress);
    }

    private AuthResponse completeLogin(User user, String deviceId, String userAgent, String ipAddress) {
        user.setMfaChallengeHash(null);
        user.setMfaChallengeExpiresAt(null);
        user.setFailedLoginAttempts(0);
        user.setLastLoginAt(Instant.now());
        if (user.getStatus() == UserStatus.LOCKED && user.getAccountLockedUntil() != null && user.getAccountLockedUntil().isBefore(Instant.now())) {
            user.setStatus(UserStatus.ACTIVE);
            user.setAccountLockedUntil(null);
        }
        userRepository.save(user);
        auditService.log(AuditEventType.LOGIN_SUCCESS, user, user, bankId(user), "Login success", AuditStatus.SUCCESS);
        UserSessionService.CreatedSession createdSession = userSessionService.createSession(user, deviceId, userAgent, ipAddress);
        String token = jwtService.generateToken(userDetailsService.loadUserByUsername(user.getUsername()), createdSession.session().getId());
        return toAuthResponse(token, user, false, createdSession.refreshToken(), createdSession.session().getId());
    }

    private void recordMfaFailure(User user) {
        user.setFailedLoginAttempts(user.getFailedLoginAttempts() + 1);
        if (user.getFailedLoginAttempts() >= 5) {
            user.setStatus(UserStatus.LOCKED);
            user.setAccountLockedUntil(Instant.now().plusSeconds(900));
            user.setMfaChallengeHash(null);
            user.setMfaChallengeExpiresAt(null);
            auditService.log(AuditEventType.ACCOUNT_LOCKED, user, user, bankId(user), "Account locked after failed MFA attempts", AuditStatus.FAILURE);
            securityIncidentService.recordForUser(user, SecurityIncidentType.MULTIPLE_MFA_FAILURES, RiskLevel.HIGH, "Account locked after repeated failed MFA attempts");
        }
        userRepository.save(user);
        auditService.log(AuditEventType.MFA_CHALLENGE_FAILED, user, user, bankId(user), "Invalid MFA code", AuditStatus.FAILURE);
    }

    @Transactional(readOnly = true)
    public AuthResponse currentUser(String username, Long currentSessionId) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        String token = jwtService.generateToken(userDetailsService.loadUserByUsername(user.getUsername()), currentSessionId);
        return toAuthResponse(token, user, false, null, currentSessionId);
    }

    @Transactional
    public AuthResponse refresh(RefreshTokenRequest request) {
        UserSessionService.CreatedSession rotatedSession = userSessionService.rotateRefreshToken(request.refreshToken());
        UserSession session = rotatedSession.session();
        User user = session.getUser();
        String token = jwtService.generateToken(userDetailsService.loadUserByUsername(user.getUsername()), session.getId());
        return toAuthResponse(token, user, false, rotatedSession.refreshToken(), session.getId());
    }

    @Transactional(readOnly = true)
    public List<UserSessionResponse> sessions(String username, Long currentSessionId) {
        User user = findUser(username);
        return userSessionService.listSessions(user, currentSessionId);
    }

    @Transactional
    public void logoutOtherSessions(String username, Long currentSessionId) {
        User user = findUser(username);
        userSessionService.revokeOtherSessions(user, currentSessionId);
    }

    public Long currentSessionId(String accessToken) {
        return jwtService.extractSessionId(accessToken);
    }

    @Transactional
    public MfaSetupResponse startMfaSetup(String username) {
        User user = findUser(username);
        if (user.isMfaEnabled()) {
            throw new BusinessException("MFA is already enabled");
        }
        String secret;
        do {
            secret = totpService.generateSecret();
        } while (userRepository.existsByMfaSecret(secret));
        user.setMfaSecret(secret);
        userRepository.save(user);
        String otpAuthUri = totpService.otpAuthUri(user.getUsername(), secret);
        auditService.log(AuditEventType.MFA_SETUP_STARTED, user, user, bankId(user), "MFA setup started", AuditStatus.SUCCESS);
        return new MfaSetupResponse(secret, otpAuthUri, totpService.qrCodeDataUri(otpAuthUri));
    }

    @Transactional
    public AuthResponse verifyMfaSetup(String username, MfaVerifyRequest request, Long currentSessionId) {
        User user = findUser(username);
        if (isBlank(user.getMfaSecret())) {
            throw new BusinessException("Start MFA setup before verifying a code");
        }
        if (!totpService.verify(user.getMfaSecret(), request.code())) {
            auditService.log(AuditEventType.MFA_CHALLENGE_FAILED, user, user, bankId(user), "MFA setup rejected: invalid code", AuditStatus.FAILURE);
            throw new BusinessException("Invalid MFA code");
        }
        user.setMfaEnabled(true);
        user.setMfaEnabledAt(Instant.now());
        user = userRepository.save(user);
        auditService.log(AuditEventType.MFA_ENABLED, user, user, bankId(user), "MFA enabled", AuditStatus.SUCCESS);
        String token = jwtService.generateToken(userDetailsService.loadUserByUsername(user.getUsername()), currentSessionId);
        return toAuthResponse(token, user, false, null, currentSessionId);
    }

    @Transactional
    public AuthResponse disableMfa(String username, MfaVerifyRequest request, Long currentSessionId) {
        User user = findUser(username);
        if (!user.isMfaEnabled()) {
            String token = jwtService.generateToken(userDetailsService.loadUserByUsername(user.getUsername()), currentSessionId);
            return toAuthResponse(token, user, false, null, currentSessionId);
        }
        if (!totpService.verify(user.getMfaSecret(), request.code())) {
            auditService.log(AuditEventType.MFA_CHALLENGE_FAILED, user, user, bankId(user), "MFA disable rejected: invalid code", AuditStatus.FAILURE);
            throw new BusinessException("Invalid MFA code");
        }
        user.setMfaEnabled(false);
        user.setMfaSecret(null);
        user.setMfaEnabledAt(null);
        user.setMfaChallengeHash(null);
        user.setMfaChallengeExpiresAt(null);
        user = userRepository.save(user);
        auditService.log(AuditEventType.MFA_DISABLED, user, user, bankId(user), "MFA disabled", AuditStatus.SUCCESS);
        String token = jwtService.generateToken(userDetailsService.loadUserByUsername(user.getUsername()), currentSessionId);
        return toAuthResponse(token, user, false, null, currentSessionId);
    }

    @Transactional(readOnly = true)
    public ProfileResponse profile(String username) {
        User user = findUser(username);
        return new ProfileResponse(user.getFullName(), user.getEmail(), user.getProfilePhotoDataUrl());
    }

    @Transactional
    public ProfileResponse updateProfile(String username, ProfileUpdateRequest request) {
        User user = findUser(username);
        if (!isBlank(request.profilePhotoDataUrl())
                && !request.profilePhotoDataUrl().matches("^data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=\\r\\n]+$")) {
            throw new BusinessException("Profile photo must be a PNG, JPEG, or WebP image");
        }
        Long userId = user.getId();
        String normalizedEmail = request.email().trim().toLowerCase();
        userRepository.findByEmail(normalizedEmail)
                .filter(existing -> !existing.getId().equals(userId))
                .ifPresent(existing -> {
                    throw new BusinessException("Email already exists");
                });
        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setProfilePhotoDataUrl(isBlank(request.profilePhotoDataUrl()) ? null : request.profilePhotoDataUrl());
        user = userRepository.save(user);
        auditService.log(AuditEventType.USER_UPDATED, user, user, bankId(user), "User updated their profile", AuditStatus.SUCCESS);
        return new ProfileResponse(user.getFullName(), user.getEmail(), user.getProfilePhotoDataUrl());
    }

    @Transactional(readOnly = true)
    public UserPreferencesResponse preferences(String username) {
        User user = findUser(username);
        return toPreferencesResponse(user);
    }

    @Transactional
    public UserPreferencesResponse updatePreferences(String username, UserPreferencesUpdateRequest request) {
        User user = findUser(username);
        user.setCriticalAlertEmails(request.criticalAlertEmails());
        user.setDailySummaryReport(request.dailySummaryReport());
        user.setSessionTimeoutMinutes(request.sessionTimeoutMinutes());
        user = userRepository.save(user);
        userSessionService.refreshTimeoutForUser(user);
        auditService.log(AuditEventType.USER_UPDATED, user, user, bankId(user), "User updated notification and session preferences", AuditStatus.SUCCESS);
        return toPreferencesResponse(user);
    }

    @Transactional
    public AuthResponse changePassword(String username, ChangePasswordRequest request, Long currentSessionId) {
        User user = userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmail(username))
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            auditService.log(AuditEventType.LOGIN_FAILED, user, user, bankId(user), "Password change rejected: current password mismatch", AuditStatus.FAILURE);
            throw new BusinessException("Current password is incorrect");
        }
        passwordPolicyService.validateNewPassword(user, request.newPassword());
        String previousPasswordHash = user.getPasswordHash();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordStatus(PasswordStatus.PERMANENT);
        user.setMustChangePassword(false);
        user.setTemporaryPasswordExpiresAt(null);
        user.setFailedLoginAttempts(0);
        user.setAccountLockedUntil(null);
        user.setStatus(UserStatus.ACTIVE);
        user = userRepository.save(user);
        passwordPolicyService.rememberPasswordHash(user, previousPasswordHash);
        userSessionService.revokeOtherSessions(user, currentSessionId);
        auditService.log(AuditEventType.PASSWORD_CHANGED, user, user, bankId(user), "User changed password", AuditStatus.SUCCESS);
        String token = jwtService.generateToken(userDetailsService.loadUserByUsername(user.getUsername()), currentSessionId);
        return toAuthResponse(token, user, false, null, currentSessionId);
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmail(username))
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
    }

    private AuthResponse toAuthResponse(String token, User user, boolean mfaRequired, String refreshToken, Long sessionId) {
        return toAuthResponse(token, user, mfaRequired, refreshToken, sessionId, null);
    }

    private AuthResponse toAuthResponse(String token, User user, boolean mfaRequired, String refreshToken, Long sessionId, String mfaChallengeToken) {
        return new AuthResponse(
                token,
                "Bearer",
                refreshToken,
                sessionId,
                token == null ? null : jwtService.expiresAtFromNow(),
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.getRoles().stream().map(Role::getName).collect(Collectors.toSet()),
                bankId(user),
                user.isMustChangePassword(),
                user.isMfaEnabled(),
                mfaRequired,
                mfaChallengeToken,
                user.getSessionTimeoutMinutes()
        );
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private UserPreferencesResponse toPreferencesResponse(User user) {
        return new UserPreferencesResponse(
                user.isCriticalAlertEmails(),
                user.isDailySummaryReport(),
                user.getSessionTimeoutMinutes(),
                user.isMfaEnabled()
        );
    }

    private Long bankId(User user) {
        return user.getBank() == null ? null : user.getBank().getId();
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to hash MFA challenge", ex);
        }
    }

    private boolean constantTimeEquals(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.US_ASCII),
                actual.getBytes(StandardCharsets.US_ASCII)
        );
    }
}
