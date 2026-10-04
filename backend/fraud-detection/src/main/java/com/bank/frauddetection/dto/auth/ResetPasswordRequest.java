package com.bank.frauddetection.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Step 2: submit the OTP code + new password to complete the reset.
 */
public record ResetPasswordRequest(
        @NotBlank @Size(max = 160) String identifier,
        @NotBlank @Size(min = 6, max = 10) String code,
        @NotBlank @Size(min = 12, max = 120) String newPassword
) {
    @Override
    public String toString() {
        return "ResetPasswordRequest[identifier=" + identifier + ", code=<redacted>, newPassword=<redacted>]";
    }
}
