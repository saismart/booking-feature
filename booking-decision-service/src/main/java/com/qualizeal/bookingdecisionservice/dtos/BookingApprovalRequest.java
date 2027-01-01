package com.qualizeal.bookingdecisionservice.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record BookingApprovalRequest(
        @NotBlank(message = "bookingId is required")
        String bookingId,

        @NotNull(message = "customerStatus is required")
        CustomerStatus customerStatus,

        @NotNull(message = "flightStatus is required")
        FlightStatus flightStatus,

        @NotNull(message = "pricingStatus is required")
        PricingStatus pricingStatus,

        BigDecimal finalFare
) {}
