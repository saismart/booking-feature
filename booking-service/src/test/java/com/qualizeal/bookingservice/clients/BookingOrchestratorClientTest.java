package com.qualizeal.bookingservice.clients;

import com.qualizeal.bookingservice.dtos.BookingRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class BookingOrchestratorClientTest {

    @Test
    void returns503WhenOrchestratorUnavailable() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8080");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BookingOrchestratorClient client = new BookingOrchestratorClient(builder.build());

        server.expect(requestTo("http://localhost:8080/api/v1/booking-decisions/evaluate"))
                .andExpect(header("X-Correlation-Id", "corr-1"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> client.evaluate(
                new BookingRequest("B001", "C001", "F001", "ECONOMY", 2), "corr-1"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

        server.verify();
    }

    @Test
    void returns502WhenApprovedResponseMissingFinalFare() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8080");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BookingOrchestratorClient client = new BookingOrchestratorClient(builder.build());

        String malformed = """
                {
                  "bookingId": "B001",
                  "status": "APPROVED",
                  "customerStatus": "ELIGIBLE",
                  "flightStatus": "APPROVED",
                  "pricingStatus": "COMPLETED",
                  "currency": "INR",
                  "finalFare": null,
                  "ruleVersion": "1.0.0",
                  "decisionId": "DB-1",
                  "correlationId": "corr-2",
                  "reasons": [],
                  "rulesFired": 1,
                  "executionTimeMs": 5,
                  "subdecisions": []
                }
                """;

        server.expect(requestTo("http://localhost:8080/api/v1/booking-decisions/evaluate"))
                .andExpect(header("X-Correlation-Id", "corr-2"))
                .andRespond(withSuccess(malformed, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.evaluate(
                new BookingRequest("B001", "C001", "F001", "ECONOMY", 2), "corr-2"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_GATEWAY));

        server.verify();
    }

    @Test
    void returns502WhenOrchestratorReturns502() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8080");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BookingOrchestratorClient client = new BookingOrchestratorClient(builder.build());

        server.expect(requestTo("http://localhost:8080/api/v1/booking-decisions/evaluate"))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertThatThrownBy(() -> client.evaluate(
                new BookingRequest("B001", "C001", "F001", "ECONOMY", 2), "corr-3"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_GATEWAY));

        server.verify();
    }
}
