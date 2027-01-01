package com.qualizeal.bookingorchestrator.dtos;

import java.math.BigDecimal;
import java.util.List;

public record BookingEvaluationResponse(
        String bookingId,
        String status,
        String customerStatus,
        String flightStatus,
        String pricingStatus,
        String currency,
        BigDecimal finalFare,
        String ruleVersion,
        String decisionId,
        String correlationId,
        List<String> reasons,
        int rulesFired,
        long executionTimeMs,
        List<SubdecisionRef> subdecisions
) {}
