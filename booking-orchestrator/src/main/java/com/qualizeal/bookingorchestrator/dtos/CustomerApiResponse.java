package com.qualizeal.bookingorchestrator.dtos;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record CustomerApiResponse(
        String customerId,
        String customerName,
        LocalDate dob,
        Integer age,
        boolean kycVerified,
        String status,
        String decisionId,
        String ruleVersion,
        LocalDateTime createdAt
) {}
