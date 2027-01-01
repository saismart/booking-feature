package com.qualizeal.bookingdecisionservice.dtos;

import java.util.List;

public record BookingDecisionResponse(
        String decisionId,
        String status,
        List<String> reasons,
        String ruleVersion,
        int rulesFired,
        long executionTimeMs,
        String correlationId
) {}
