package com.qualizeal.bookingorchestrator.dtos;

public record SubdecisionRef(
        String domain,
        String decisionId,
        String ruleVersion
) {}
