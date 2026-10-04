package com.bank.frauddetection.dto.auth;

public record MfaSetupResponse(
        String secret,
        String otpAuthUri,
        String qrCodeUrl
) {
    @Override
    public String toString() {
        return "MfaSetupResponse[secret=<redacted>, otpAuthUri=<redacted>, qrCodeUrl=<redacted>]";
    }
}
