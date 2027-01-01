package com.qualizeal.bookingservice.dtos;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record BookingResponse(
        String bookingId,
        String customerId,
        String flightId,
        String flightClass,
        Integer seats,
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
        Integer rulesFired,
        Long executionTimeMs,
        List<SubdecisionRef> subdecisions,
        Instant createdAt,
        Instant updatedAt
) {}
