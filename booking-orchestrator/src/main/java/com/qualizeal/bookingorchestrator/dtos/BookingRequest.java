package com.qualizeal.bookingorchestrator.dtos;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record BookingRequest(
        @NotBlank(message = "bookingId is required")
        String bookingId,

        @NotBlank(message = "customerId is required")
        String customerId,

        @NotBlank(message = "flightId is required")
        String flightId,

        @NotBlank(message = "flightClass is required")
        String flightClass,

        @NotNull(message = "seats is required")
        @Min(value = 1, message = "seats must be at least 1")
        Integer seats
) {}
