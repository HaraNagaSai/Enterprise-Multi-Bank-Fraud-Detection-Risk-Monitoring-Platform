package com.bank.frauddetection.dto.feedback;

import java.util.Map;

public record FeedbackSummaryResponse(
        long totalEntries,
        Map<String, Long> verdictCounts,
        double truePositiveRate,
        double falsePositiveRate
) {}
