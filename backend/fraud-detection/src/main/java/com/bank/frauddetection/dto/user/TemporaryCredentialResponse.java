package com.bank.frauddetection.dto.user;

import java.time.Instant;

public record TemporaryCredentialResponse(
        UserResponse user,
        String temporaryPassword,
        Instant expiresAt
) {
    @Override
    public String toString() {
        return "TemporaryCredentialResponse[userId=" + (user == null ? null : user.id())
                + ", temporaryPassword=<redacted>, expiresAt=" + expiresAt + "]";
    }
}
