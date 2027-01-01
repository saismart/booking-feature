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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingOrchestrationServiceTest {

    @Mock
    private CustomerClient customerClient;

    @Mock
    private FlightClient flightClient;

    @Mock
    private PricingClient pricingClient;

    @Mock
    private BookingDecisionClient bookingDecisionClient;

    @InjectMocks
    private BookingOrchestrationService service;

    @Test
    void goldenBookingCallsAllServicesInOrderAndReturnsApproved() {
        BookingRequest request = new BookingRequest("B001", "C001", "F001", "ECONOMY", 2);

        when(customerClient.getCustomer("C001", "corr-001")).thenReturn(Optional.of(
                new CustomerApiResponse("C001", "Lab Customer", LocalDate.of(1990, 5, 15),
                        36, true, "ELIGIBLE", "DC-1", "1.0.0", LocalDateTime.now())
        ));
        when(flightClient.checkAvailability(new FlightAvailabilityRequest("F001", "ECONOMY", 2), "corr-001"))
                .thenReturn(Optional.of(new DecisionEnvelope("DF-1", "APPROVED", List.of(), "1.0.0", 1, 5, "corr-001")));
        when(pricingClient.getQuote(new PricingQuoteRequest("F001", "ECONOMY", 2), "corr-001"))
                .thenReturn(Optional.of(new PricingDecisionResponse("DP-1", "COMPLETED", List.of(), "1.0.0", 2, 7,
                        "corr-001", "INR", new BigDecimal("5000.00"), 2, new BigDecimal("5"),
                        new BigDecimal("500.00"), new BigDecimal("475.00"), new BigDecimal("9975.00"))));
        when(bookingDecisionClient.evaluateBooking(
                new BookingApprovalRequest("B001", "ELIGIBLE", "APPROVED", "COMPLETED", new BigDecimal("9975.00")),
                "corr-001"))
                .thenReturn(new DecisionEnvelope("DB-1", "APPROVED", List.of(), "1.0.0", 1, 3, "corr-001"));

        BookingEvaluationResponse result = service.evaluate(request, "corr-001");

        assertThat(result.status()).isEqualTo("APPROVED");
        assertThat(result.customerStatus()).isEqualTo("ELIGIBLE");
        assertThat(result.flightStatus()).isEqualTo("APPROVED");
        assertThat(result.pricingStatus()).isEqualTo("COMPLETED");
        assertThat(result.currency()).isEqualTo("INR");
        assertThat(result.finalFare()).isEqualByComparingTo("9975.00");
        assertThat(result.decisionId()).isEqualTo("DB-1");
        assertThat(result.correlationId()).isEqualTo("corr-001");
        assertThat(result.subdecisions()).hasSize(3);

        InOrder order = inOrder(customerClient, flightClient, pricingClient, bookingDecisionClient);
        order.verify(customerClient).getCustomer("C001", "corr-001");
        order.verify(flightClient).checkAvailability(any(), eq("corr-001"));
        order.verify(pricingClient).getQuote(any(), eq("corr-001"));
        order.verify(bookingDecisionClient).evaluateBooking(any(), eq("corr-001"));
    }

    @Test
    void missingCustomerShortCircuitsFlightAndPricing() {
        BookingRequest request = new BookingRequest("B002", "C999", "F001", "ECONOMY", 2);

        when(customerClient.getCustomer("C999", "corr-002")).thenReturn(Optional.empty());
        when(bookingDecisionClient.evaluateBooking(
                new BookingApprovalRequest("B002", "INELIGIBLE", "NOT_EVALUATED", "NOT_EVALUATED", null),
                "corr-002"))
                .thenReturn(new DecisionEnvelope("DB-2", "REJECTED", List.of("Customer is not eligible"), "1.0.0", 1, 2, "corr-002"));

        BookingEvaluationResponse result = service.evaluate(request, "corr-002");

        assertThat(result.status()).isEqualTo("REJECTED");
        assertThat(result.customerStatus()).isEqualTo("INELIGIBLE");
        assertThat(result.flightStatus()).isEqualTo("NOT_EVALUATED");
        assertThat(result.pricingStatus()).isEqualTo("NOT_EVALUATED");
        assertThat(result.finalFare()).isNull();
        assertThat(result.currency()).isNull();
        assertThat(result.subdecisions()).isEmpty();

        verifyNoInteractions(flightClient, pricingClient);
    }

    @Test
    void flightRejectedShortCircuitsPricing() {
        BookingRequest request = new BookingRequest("B003", "C001", "F002", "ECONOMY", 4);

        when(customerClient.getCustomer("C001", "corr-003")).thenReturn(Optional.of(
                new CustomerApiResponse("C001", "Lab Customer", LocalDate.of(1990, 5, 15),
                        36, true, "ELIGIBLE", "DC-1", "1.0.0", LocalDateTime.now())
        ));
        when(flightClient.checkAvailability(any(), eq("corr-003")))
                .thenReturn(Optional.of(new DecisionEnvelope("DF-3", "REJECTED", List.of("Insufficient seats"), "1.0.0", 1, 4, "corr-003")));
        when(bookingDecisionClient.evaluateBooking(
                new BookingApprovalRequest("B003", "ELIGIBLE", "REJECTED", "NOT_EVALUATED", null),
                "corr-003"))
                .thenReturn(new DecisionEnvelope("DB-3", "REJECTED", List.of("Flight not approved"), "1.0.0", 1, 2, "corr-003"));

        BookingEvaluationResponse result = service.evaluate(request, "corr-003");

        assertThat(result.status()).isEqualTo("REJECTED");
        assertThat(result.flightStatus()).isEqualTo("REJECTED");
        assertThat(result.pricingStatus()).isEqualTo("NOT_EVALUATED");
        assertThat(result.finalFare()).isNull();
        assertThat(result.subdecisions()).hasSize(2);

        verifyNoInteractions(pricingClient);
    }

    @Test
    void unknownFlight404TreatedAsRejectedAndSkipsPricing() {
        BookingRequest request = new BookingRequest("B004", "C001", "F999", "ECONOMY", 1);

        when(customerClient.getCustomer("C001", "corr-004")).thenReturn(Optional.of(
                new CustomerApiResponse("C001", "Lab Customer", LocalDate.of(1990, 5, 15),
                        36, true, "ELIGIBLE", "DC-1", "1.0.0", LocalDateTime.now())
        ));
        when(flightClient.checkAvailability(any(), eq("corr-004"))).thenReturn(Optional.empty());
        when(bookingDecisionClient.evaluateBooking(
                new BookingApprovalRequest("B004", "ELIGIBLE", "REJECTED", "NOT_EVALUATED", null),
                "corr-004"))
                .thenReturn(new DecisionEnvelope("DB-4", "REJECTED", List.of("Flight not approved"), "1.0.0", 1, 2, "corr-004"));

        BookingEvaluationResponse result = service.evaluate(request, "corr-004");

        assertThat(result.status()).isEqualTo("REJECTED");
        assertThat(result.flightStatus()).isEqualTo("REJECTED");
        assertThat(result.pricingStatus()).isEqualTo("NOT_EVALUATED");
        verifyNoInteractions(pricingClient);
    }

    @Test
    void unknownFare404TreatedAsPricingRejected() {
        BookingRequest request = new BookingRequest("B005", "C001", "F002", "BUSINESS", 1);

        when(customerClient.getCustomer("C001", "corr-005")).thenReturn(Optional.of(
                new CustomerApiResponse("C001", "Lab Customer", LocalDate.of(1990, 5, 15),
                        36, true, "ELIGIBLE", "DC-1", "1.0.0", LocalDateTime.now())
        ));
        when(flightClient.checkAvailability(any(), eq("corr-005")))
                .thenReturn(Optional.of(new DecisionEnvelope("DF-5", "APPROVED", List.of(), "1.0.0", 1, 3, "corr-005")));
        when(pricingClient.getQuote(any(), eq("corr-005"))).thenReturn(Optional.empty());
        when(bookingDecisionClient.evaluateBooking(
                new BookingApprovalRequest("B005", "ELIGIBLE", "APPROVED", "REJECTED", null),
                "corr-005"))
                .thenReturn(new DecisionEnvelope("DB-5", "REJECTED", List.of("Pricing not completed"), "1.0.0", 1, 2, "corr-005"));

        BookingEvaluationResponse result = service.evaluate(request, "corr-005");

        assertThat(result.status()).isEqualTo("REJECTED");
        assertThat(result.pricingStatus()).isEqualTo("REJECTED");
        assertThat(result.finalFare()).isNull();
        assertThat(result.subdecisions()).hasSize(2);
    }

    @Test
    void bookingDecisionServiceUnavailablePropagates503() {
        BookingRequest request = new BookingRequest("B006", "C001", "F001", "ECONOMY", 2);

        when(customerClient.getCustomer("C001", "corr-006")).thenReturn(Optional.of(
                new CustomerApiResponse("C001", "Lab Customer", LocalDate.of(1990, 5, 15),
                        36, true, "ELIGIBLE", "DC-1", "1.0.0", LocalDateTime.now())
        ));
        when(flightClient.checkAvailability(any(), eq("corr-006")))
                .thenReturn(Optional.of(new DecisionEnvelope("DF-6", "APPROVED", List.of(), "1.0.0", 1, 3, "corr-006")));
        when(pricingClient.getQuote(any(), eq("corr-006")))
                .thenReturn(Optional.of(new PricingDecisionResponse("DP-6", "COMPLETED", List.of(), "1.0.0", 2, 5,
                        "corr-006", "INR", new BigDecimal("5000.00"), 2, new BigDecimal("5"),
                        new BigDecimal("500.00"), new BigDecimal("475.00"), new BigDecimal("9975.00"))));
        when(bookingDecisionClient.evaluateBooking(any(), eq("corr-006")))
                .thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking decision service unavailable"));

        assertThatThrownBy(() -> service.evaluate(request, "corr-006"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void customerService5xxPropagates503WithoutCallingDownstream() {
        BookingRequest request = new BookingRequest("B007", "C001", "F001", "ECONOMY", 2);

        when(customerClient.getCustomer("C001", "corr-007"))
                .thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Customer service unavailable"));

        assertThatThrownBy(() -> service.evaluate(request, "corr-007"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

        verifyNoInteractions(flightClient, pricingClient, bookingDecisionClient);
    }
}
