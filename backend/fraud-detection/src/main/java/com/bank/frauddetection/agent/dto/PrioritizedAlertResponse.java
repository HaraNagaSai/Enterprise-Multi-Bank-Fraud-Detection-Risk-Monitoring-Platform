package com.bank.frauddetection.agent.dto;

import com.bank.frauddetection.dto.alert.AlertResponse;

public record PrioritizedAlertResponse(
        AlertResponse alert,
        AlertPrioritizationResponse prioritization
) {
}
