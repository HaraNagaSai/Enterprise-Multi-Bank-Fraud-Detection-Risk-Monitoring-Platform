package com.bank.frauddetection.controller;

import com.bank.frauddetection.dto.auth.AuthResponse;
import com.bank.frauddetection.dto.auth.ChangePasswordRequest;
import com.bank.frauddetection.dto.auth.ForgotPasswordRequest;
import com.bank.frauddetection.dto.auth.ForgotPasswordResponse;
import com.bank.frauddetection.dto.auth.LoginRequest;
import com.bank.frauddetection.dto.auth.MfaSetupResponse;
import com.bank.frauddetection.dto.auth.MfaLoginRequest;
import com.bank.frauddetection.dto.auth.MfaVerifyRequest;
import com.bank.frauddetection.dto.auth.ProfileResponse;
import com.bank.frauddetection.dto.auth.ProfileUpdateRequest;
import com.bank.frauddetection.dto.auth.RefreshTokenRequest;
import com.bank.frauddetection.dto.auth.ResetPasswordRequest;
import com.bank.frauddetection.dto.auth.UserSessionResponse;
import com.bank.frauddetection.dto.auth.UserPreferencesResponse;
import com.bank.frauddetection.dto.auth.UserPreferencesUpdateRequest;
import com.bank.frauddetection.service.AuthService;
import com.bank.frauddetection.service.ForgotPasswordService;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final ForgotPasswordService forgotPasswordService;

    public AuthController(AuthService authService, ForgotPasswordService forgotPasswordService) {
        this.authService = authService;
        this.forgotPasswordService = forgotPasswordService;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return authService.login(request, deviceId(httpRequest), httpRequest.getHeader("User-Agent"), ipAddress(httpRequest));
    }

    @PostMapping("/mfa/complete")
    public AuthResponse completeMfa(@Valid @RequestBody MfaLoginRequest request, HttpServletRequest httpRequest) {
        return authService.completeMfa(request, deviceId(httpRequest), httpRequest.getHeader("User-Agent"), ipAddress(httpRequest));
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return authService.refresh(request);
    }

    @GetMapping("/me")
    public AuthResponse me(Principal principal, HttpServletRequest request) {
        return authService.currentUser(principal.getName(), currentSessionId(request));
    }

    @PostMapping("/change-password")
    public AuthResponse changePassword(@Valid @RequestBody ChangePasswordRequest request, Principal principal, HttpServletRequest httpRequest) {
        return authService.changePassword(principal.getName(), request, currentSessionId(httpRequest));
    }

    @PostMapping("/mfa/setup")
    public MfaSetupResponse startMfaSetup(Principal principal) {
        return authService.startMfaSetup(principal.getName());
    }

    @PostMapping("/mfa/verify")
    public AuthResponse verifyMfaSetup(@Valid @RequestBody MfaVerifyRequest request, Principal principal, HttpServletRequest httpRequest) {
        return authService.verifyMfaSetup(principal.getName(), request, currentSessionId(httpRequest));
    }

    @PostMapping("/mfa/disable")
    public AuthResponse disableMfa(@Valid @RequestBody MfaVerifyRequest request, Principal principal, HttpServletRequest httpRequest) {
        return authService.disableMfa(principal.getName(), request, currentSessionId(httpRequest));
    }

    @GetMapping("/sessions")
    public List<UserSessionResponse> sessions(Principal principal, HttpServletRequest request) {
        return authService.sessions(principal.getName(), currentSessionId(request));
    }

    @PostMapping("/sessions/logout-others")
    public void logoutOtherSessions(Principal principal, HttpServletRequest request) {
        authService.logoutOtherSessions(principal.getName(), currentSessionId(request));
    }

    @GetMapping("/profile")
    public ProfileResponse profile(Principal principal) {
        return authService.profile(principal.getName());
    }

    @PutMapping("/profile")
    public ProfileResponse updateProfile(@Valid @RequestBody ProfileUpdateRequest request, Principal principal) {
        return authService.updateProfile(principal.getName(), request);
    }

    @GetMapping("/preferences")
    public UserPreferencesResponse preferences(Principal principal) {
        return authService.preferences(principal.getName());
    }

    @PutMapping("/preferences")
    public UserPreferencesResponse updatePreferences(@Valid @RequestBody UserPreferencesUpdateRequest request, Principal principal) {
        return authService.updatePreferences(principal.getName(), request);
    }

    /**
     * Step 1: Request a password reset OTP via EMAIL or SMS.
     * Public endpoint — no authentication required.
     * Always returns 200 OK with generic message (prevents user enumeration).
     */
    @PostMapping("/forgot-password")
    public ForgotPasswordResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return forgotPasswordService.requestOtp(request);
    }

    /**
     * Step 2: Submit OTP + new password to complete the reset.
     * Public endpoint — no authentication required.
     */
    @PostMapping("/reset-password")
    public ForgotPasswordResponse resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return forgotPasswordService.resetPassword(request);
    }

    private String deviceId(HttpServletRequest request) {
        String value = request.getHeader("X-Device-Id");
        return value == null || value.isBlank() ? "browser-session" : value;
    }

    private String ipAddress(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

    private Long currentSessionId(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        return authService.currentSessionId(authHeader.substring(7));
    }
}
