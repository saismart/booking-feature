package com.qualizeal.bookingorchestrator.dtos;

import java.math.BigDecimal;

public record BookingApprovalRequest(
        String bookingId,
        String customerStatus,
        String flightStatus,
        String pricingStatus,
        BigDecimal finalFare
) {}
