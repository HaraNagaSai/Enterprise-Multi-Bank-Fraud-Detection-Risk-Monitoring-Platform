package com.bank.frauddetection.dto.feedback;

import com.bank.frauddetection.enums.AnalystVerdict;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record FeedbackRequest(
        @NotNull Long transactionId,
        Long fraudCaseId,
        @NotNull AnalystVerdict analystVerdict,
        @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal confidence,
        @Size(max = 2000) String notes
) {}
