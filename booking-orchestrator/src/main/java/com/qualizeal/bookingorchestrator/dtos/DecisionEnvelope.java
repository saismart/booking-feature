package com.qualizeal.bookingorchestrator.dtos;

import java.util.List;

public record DecisionEnvelope(
        String decisionId,
        String status,
        List<String> reasons,
        String ruleVersion,
        int rulesFired,
        long executionTimeMs,
        String correlationId
) {}
