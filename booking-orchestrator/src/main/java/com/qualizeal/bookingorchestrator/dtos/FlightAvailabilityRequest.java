package com.qualizeal.bookingorchestrator.dtos;

import java.util.List;

public record FlightAvailabilityRequest(
        String flightId,
        String flightClass,
        Integer seats
) {}
