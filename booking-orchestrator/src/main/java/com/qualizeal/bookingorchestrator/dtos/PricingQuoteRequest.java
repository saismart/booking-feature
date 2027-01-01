package com.qualizeal.bookingorchestrator.dtos;

public record PricingQuoteRequest(
        String flightId,
        String flightClass,
        Integer seats
) {}
