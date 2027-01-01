package com.qualizeal.bookingorchestrator.controllers;

import com.qualizeal.bookingorchestrator.dtos.BookingEvaluationResponse;
import com.qualizeal.bookingorchestrator.dtos.SubdecisionRef;
import com.qualizeal.bookingorchestrator.services.BookingOrchestrationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BookingOrchestratorController.class)
@Import(GlobalExceptionHandler.class)
class BookingOrchestratorControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookingOrchestrationService service;

    @Test
    void evaluatesGoldenRequestAndReturnsEnvelope() throws Exception {
        BookingEvaluationResponse response = new BookingEvaluationResponse(
                "B001", "APPROVED", "ELIGIBLE", "APPROVED", "COMPLETED",
                "INR", new BigDecimal("9975.00"), "1.0.0", "DB-1", "corr-001",
                List.of(), 1, 8,
                List.of(
                        new SubdecisionRef("customer", "DC-1", "1.0.0"),
                        new SubdecisionRef("flight", "DF-1", "1.0.0"),
                        new SubdecisionRef("pricing", "DP-1", "1.0.0")
                )
        );

        when(service.evaluate(any(), eq("corr-001"))).thenReturn(response);

        String payload = """
                {
                  "bookingId": "B001",
                  "customerId": "C001",
                  "flightId": "F001",
                  "flightClass": "ECONOMY",
                  "seats": 2
                }
                """;

        mockMvc.perform(post("/api/v1/booking-decisions/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Correlation-Id", "corr-001")
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", "corr-001"))
                .andExpect(jsonPath("$.bookingId").value("B001"))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.finalFare").value(9975.00))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.subdecisions.length()").value(3));
    }

    @Test
    void returns503WhenDownstreamUnavailable() throws Exception {
        when(service.evaluate(any(), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking decision service unavailable"));

        String payload = """
                {
                  "bookingId": "B006",
                  "customerId": "C001",
                  "flightId": "F001",
                  "flightClass": "ECONOMY",
                  "seats": 2
                }
                """;

        mockMvc.perform(post("/api/v1/booking-decisions/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));
    }

    @Test
    void returns400WhenSeatsInvalid() throws Exception {
        String payload = """
                {
                  "bookingId": "B007",
                  "customerId": "C001",
                  "flightId": "F001",
                  "flightClass": "ECONOMY",
                  "seats": 0
                }
                """;

        mockMvc.perform(post("/api/v1/booking-decisions/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
