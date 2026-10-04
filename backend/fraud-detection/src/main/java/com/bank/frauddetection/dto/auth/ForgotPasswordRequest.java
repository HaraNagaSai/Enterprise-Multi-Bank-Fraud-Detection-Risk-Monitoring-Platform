package com.bank.frauddetection.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Step 1: request an OTP code via EMAIL or SMS.
 * identifier = username or email address.
 * channel    = "EMAIL" or "SMS".
 */
public record ForgotPasswordRequest(
        @NotBlank @Size(max = 160) String identifier,
        @NotBlank @Pattern(regexp = "EMAIL|SMS", message = "channel must be EMAIL or SMS") String channel
) {}
