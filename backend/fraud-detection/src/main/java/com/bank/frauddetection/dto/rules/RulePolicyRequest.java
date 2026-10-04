package com.bank.frauddetection.dto.rules;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RulePolicyRequest(
        @NotBlank @Size(max = 80) String ruleKey,
        @NotBlank @Size(max = 240) String description,
        @Min(-100) @Max(100) int scoreDelta,
        boolean enabled
) {}
