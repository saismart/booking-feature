package com.qualizeal.bookingorchestrator.dtos;

import java.math.BigDecimal;
import java.util.List;

public record PricingDecisionResponse(
        String decisionId,
        String status,
        List<String> reasons,
        String ruleVersion,
        int rulesFired,
        long executionTimeMs,
        String correlationId,
        String currency,
        BigDecimal baseFare,
        Integer seats,
        BigDecimal discountPercentage,
        BigDecimal discountAmount,
        BigDecimal taxAmount,
        BigDecimal finalFare
) {}
