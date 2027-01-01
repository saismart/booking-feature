package com.qualizeal.bookingservice.dtos;

public record BookingOutcome(
        BookingResponse response,
        int httpStatus
) {}
