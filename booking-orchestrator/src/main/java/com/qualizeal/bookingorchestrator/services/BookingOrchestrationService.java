package com.qualizeal.bookingorchestrator.services;

import com.qualizeal.bookingorchestrator.clients.BookingDecisionClient;
import com.qualizeal.bookingorchestrator.clients.CustomerClient;
import com.qualizeal.bookingorchestrator.clients.FlightClient;
import com.qualizeal.bookingorchestrator.clients.PricingClient;
import com.qualizeal.bookingorchestrator.dtos.BookingApprovalRequest;
import com.qualizeal.bookingorchestrator.dtos.BookingEvaluationResponse;
import com.qualizeal.bookingorchestrator.dtos.BookingRequest;
import com.qualizeal.bookingorchestrator.dtos.CustomerApiResponse;
import com.qualizeal.bookingorchestrator.dtos.DecisionEnvelope;
import com.qualizeal.bookingorchestrator.dtos.FlightAvailabilityRequest;
import com.qualizeal.bookingorchestrator.dtos.PricingDecisionResponse;
import com.qualizeal.bookingorchestrator.dtos.PricingQuoteRequest;
import com.qualizeal.bookingorchestrator.dtos.SubdecisionRef;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingOrchestrationService {

    private static final String NOT_EVALUATED = "NOT_EVALUATED";

    private final CustomerClient customerClient;
    private final FlightClient flightClient;
    private final PricingClient pricingClient;
    private final BookingDecisionClient bookingDecisionClient;

    public BookingEvaluationResponse evaluate(BookingRequest request, String correlationId) {
        String effectiveCorrelationId = (correlationId == null || correlationId.isBlank())
                ? UUID.randomUUID().toString()
                : correlationId;

        List<SubdecisionRef> subdecisions = new ArrayList<>();

        // Step 1: Stored customer eligibility lookup (no re-evaluation of DOB/KYC here)
        Optional<CustomerApiResponse> customerOpt =
                customerClient.getCustomer(request.customerId(), effectiveCorrelationId);

        String customerStatus;
        if (customerOpt.isEmpty()) {
            customerStatus = "INELIGIBLE";
        } else {
            CustomerApiResponse customer = customerOpt.get();
            customerStatus = customer.status();
            if (customer.decisionId() != null && !customer.decisionId().isBlank()) {
                subdecisions.add(new SubdecisionRef("customer", customer.decisionId(), customer.ruleVersion()));
            }
        }

        // Step 2: Fresh flight availability evaluation (only if customer is ELIGIBLE)
        String flightStatus = NOT_EVALUATED;
        String pricingStatus = NOT_EVALUATED;
        String currency = null;
        BigDecimal finalFare = null;

        if ("ELIGIBLE".equals(customerStatus)) {
            FlightAvailabilityRequest flightRequest = new FlightAvailabilityRequest(
                    request.flightId(),
                    request.flightClass(),
                    request.seats()
            );
            Optional<DecisionEnvelope> flightOpt =
                    flightClient.checkAvailability(flightRequest, effectiveCorrelationId);

            if (flightOpt.isEmpty()) {
                flightStatus = "REJECTED";
            } else {
                DecisionEnvelope flightDecision = flightOpt.get();
                flightStatus = flightDecision.status();
                subdecisions.add(new SubdecisionRef("flight", flightDecision.decisionId(), flightDecision.ruleVersion()));
            }
        } else {
            log.info("Short-circuiting flight and pricing for bookingId={} (customerStatus={})",
                    request.bookingId(), customerStatus);
        }

        // Step 3: Fresh pricing quote evaluation (only if flight is APPROVED)
        if ("APPROVED".equals(flightStatus)) {
            PricingQuoteRequest pricingRequest = new PricingQuoteRequest(
                    request.flightId(),
                    request.flightClass(),
                    request.seats()
            );
            Optional<PricingDecisionResponse> pricingOpt =
                    pricingClient.getQuote(pricingRequest, effectiveCorrelationId);

            if (pricingOpt.isEmpty()) {
                pricingStatus = "REJECTED";
            } else {
                PricingDecisionResponse pricingDecision = pricingOpt.get();
                pricingStatus = pricingDecision.status();
                subdecisions.add(new SubdecisionRef("pricing", pricingDecision.decisionId(), pricingDecision.ruleVersion()));
                if ("COMPLETED".equals(pricingStatus)) {
                    currency = pricingDecision.currency();
                    finalFare = pricingDecision.finalFare();
                }
            }
        } else if ("ELIGIBLE".equals(customerStatus)) {
            log.info("Short-circuiting pricing for bookingId={} (flightStatus={})",
                    request.bookingId(), flightStatus);
        }

        // Step 4: Final booking decision via P06 (always invoked with NOT_EVALUATED for skipped steps)
        BookingApprovalRequest approvalRequest = new BookingApprovalRequest(
                request.bookingId(),
                customerStatus,
                flightStatus,
                pricingStatus,
                finalFare
        );
        DecisionEnvelope bookingDecision =
                bookingDecisionClient.evaluateBooking(approvalRequest, effectiveCorrelationId);

        log.info("Orchestration complete: bookingId={}, status={}, customerStatus={}, flightStatus={}, pricingStatus={}, finalFare={}, decisionId={}, correlationId={}",
                request.bookingId(), bookingDecision.status(), customerStatus, flightStatus,
                pricingStatus, finalFare, bookingDecision.decisionId(), effectiveCorrelationId);

        return new BookingEvaluationResponse(
                request.bookingId(),
                bookingDecision.status(),
                customerStatus,
                flightStatus,
                pricingStatus,
                currency,
                finalFare,
                bookingDecision.ruleVersion(),
                bookingDecision.decisionId(),
                effectiveCorrelationId,
                bookingDecision.reasons() == null ? List.of() : List.copyOf(bookingDecision.reasons()),
                bookingDecision.rulesFired(),
                bookingDecision.executionTimeMs(),
                List.copyOf(subdecisions)
        );
    }
}
