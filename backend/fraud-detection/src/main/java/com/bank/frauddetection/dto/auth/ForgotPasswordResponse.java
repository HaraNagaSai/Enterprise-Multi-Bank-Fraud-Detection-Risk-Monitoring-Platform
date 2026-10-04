package com.bank.frauddetection.dto.auth;

/**
 * Always returned regardless of whether the user was found (prevents user enumeration).
 */
public record ForgotPasswordResponse(String message) {}
