package com.qualizeal.bookingdecisionservice.services;

import com.qualizeal.bookingdecisionservice.dtos.BookingApprovalRequest;
import com.qualizeal.bookingdecisionservice.dtos.BookingDecisionResponse;
import com.qualizeal.bookingdecisionservice.models.BookingDecision;
import com.qualizeal.bookingdecisionservice.ruleunits.BookingRuleUnit;
import lombok.extern.slf4j.Slf4j;
import org.drools.ruleunits.api.RuleUnitInstance;
import org.drools.ruleunits.api.RuleUnitProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class BookingDecisionService {

    @Value("${decision.rules.version:1.0.0}")
    private String ruleVersion;

    public BookingDecisionResponse evaluate(BookingApprovalRequest request, String correlationId) {
        long startTime = System.nanoTime();
        String effectiveCorrelationId = (correlationId == null || correlationId.isBlank())
                ? UUID.randomUUID().toString()
                : correlationId;

        BookingDecision fact = new BookingDecision();
        fact.setBookingId(request.bookingId());
        fact.setCustomerStatus(request.customerStatus().name());
        fact.setFlightStatus(request.flightStatus().name());
        fact.setPricingStatus(request.pricingStatus().name());
        fact.setFinalFare(request.finalFare());
        fact.setStatus("PENDING");

        BookingRuleUnit unit = new BookingRuleUnit();
        unit.getBookings().add(fact);

        int rulesFired;
        try (RuleUnitInstance<BookingRuleUnit> instance =
                     RuleUnitProvider.get().createRuleUnitInstance(unit)) {
            rulesFired = instance.fire();
        }

        if ("PENDING".equals(fact.getStatus())) {
            throw new IllegalStateException("No final booking decision generated for bookingId=" + request.bookingId());
        }

        long executionTimeMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime);
        String decisionId = UUID.randomUUID().toString();

        log.info(
                "DecisionId={}, CorrelationId={}, BookingId={}, CustomerStatus={}, FlightStatus={}, PricingStatus={}, FinalFare={}, Status={}, RuleVersion={}, RulesFired={}, Time={}ms, Reasons={}",
                decisionId,
                effectiveCorrelationId,
                fact.getBookingId(),
                fact.getCustomerStatus(),
                fact.getFlightStatus(),
                fact.getPricingStatus(),
                fact.getFinalFare(),
                fact.getStatus(),
                ruleVersion,
                rulesFired,
                executionTimeMs,
                fact.getReasons()
        );

        return new BookingDecisionResponse(
                decisionId,
                fact.getStatus(),
                List.copyOf(fact.getReasons()),
                ruleVersion,
                rulesFired,
                executionTimeMs,
                effectiveCorrelationId
        );
    }
}
