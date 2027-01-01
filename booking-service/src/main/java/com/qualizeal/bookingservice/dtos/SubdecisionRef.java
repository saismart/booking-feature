package com.qualizeal.bookingservice.dtos;

public record SubdecisionRef(
        String domain,
        String decisionId,
        String ruleVersion
) {}
