package com.bank.frauddetection.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MfaLoginRequest(
        @NotBlank @Size(max = 2048) String challengeToken,
        @NotBlank @Pattern(regexp = "\\d{6}") String code
) {
    @Override
    public String toString() {
        return "MfaLoginRequest[challengeToken=<redacted>, code=<redacted>]";
    }
}
