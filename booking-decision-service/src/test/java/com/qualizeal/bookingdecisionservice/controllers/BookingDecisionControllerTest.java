package com.qualizeal.bookingdecisionservice.controllers;

import com.qualizeal.bookingdecisionservice.services.BookingDecisionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BookingDecisionController.class)
@Import({BookingDecisionService.class, GlobalExceptionHandler.class})
class BookingDecisionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void approvesGoldenBookingAndPropagatesCorrelationId() throws Exception {
        String payload = """
                {
                  "bookingId": "B001",
                  "customerStatus": "ELIGIBLE",
                  "flightStatus": "APPROVED",
                  "pricingStatus": "COMPLETED",
                  "finalFare": 9975.00
                }
                """;

        mockMvc.perform(post("/api/v1/decisions/bookings/approval")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Correlation-Id", "corr-001")
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-Id", "corr-001"))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reasons").isEmpty())
                .andExpect(jsonPath("$.ruleVersion").value("1.0.0"))
                .andExpect(jsonPath("$.rulesFired").value(1))
                .andExpect(jsonPath("$.decisionId").isNotEmpty())
                .andExpect(jsonPath("$.correlationId").value("corr-001"));
    }

    @Test
    void rejectsIneligibleCustomerWithHttp200AndGeneratesCorrelationId() throws Exception {
        String payload = """
                {
                  "bookingId": "B002",
                  "customerStatus": "INELIGIBLE",
                  "flightStatus": "NOT_EVALUATED",
                  "pricingStatus": "NOT_EVALUATED",
                  "finalFare": null
                }
                """;

        mockMvc.perform(post("/api/v1/decisions/bookings/approval")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.reasons[0]").isNotEmpty())
                .andExpect(jsonPath("$.rulesFired").value(1))
                .andExpect(jsonPath("$.correlationId").isNotEmpty());
    }

    @Test
    void rejectsFlightFailureWithHttp200() throws Exception {
        String payload = """
                {
                  "bookingId": "B003",
                  "customerStatus": "ELIGIBLE",
                  "flightStatus": "REJECTED",
                  "pricingStatus": "NOT_EVALUATED",
                  "finalFare": null
                }
                """;

        mockMvc.perform(post("/api/v1/decisions/bookings/approval")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rulesFired").value(1));
    }

    @Test
    void rejectsMissingFareWithHttp200() throws Exception {
        String payload = """
                {
                  "bookingId": "B004",
                  "customerStatus": "ELIGIBLE",
                  "flightStatus": "APPROVED",
                  "pricingStatus": "COMPLETED",
                  "finalFare": null
                }
                """;

        mockMvc.perform(post("/api/v1/decisions/bookings/approval")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rulesFired").value(1));
    }

    @Test
    void returns400ForArbitraryStatusString() throws Exception {
        String payload = """
                {
                  "bookingId": "B005",
                  "customerStatus": "MAYBE",
                  "flightStatus": "APPROVED",
                  "pricingStatus": "COMPLETED",
                  "finalFare": 5000.00
                }
                """;

        mockMvc.perform(post("/api/v1/decisions/bookings/approval")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void returns400ForBlankBookingId() throws Exception {
        String payload = """
                {
                  "bookingId": "",
                  "customerStatus": "ELIGIBLE",
                  "flightStatus": "APPROVED",
                  "pricingStatus": "COMPLETED",
                  "finalFare": 5000.00
                }
                """;

        mockMvc.perform(post("/api/v1/decisions/bookings/approval")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
