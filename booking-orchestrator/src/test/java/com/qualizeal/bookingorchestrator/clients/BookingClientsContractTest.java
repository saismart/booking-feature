package com.qualizeal.bookingorchestrator.clients;

import com.qualizeal.bookingorchestrator.dtos.BookingApprovalRequest;
import com.qualizeal.bookingorchestrator.dtos.PricingQuoteRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class BookingClientsContractTest {

    @Test
    void customer404ReturnsEmpty() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8081");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        CustomerClient client = new CustomerClient(builder.build());

        server.expect(requestTo("http://localhost:8081/api/v1/customers/C999"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Correlation-Id", "corr-c1"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(client.getCustomer("C999", "corr-c1")).isEmpty();
        server.verify();
    }

    @Test
    void customer500Returns503() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8081");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        CustomerClient client = new CustomerClient(builder.build());

        server.expect(requestTo("http://localhost:8081/api/v1/customers/C001"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Correlation-Id", "corr-c2"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client.getCustomer("C001", "corr-c2"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

        server.verify();
    }

    @Test
    void pricingCompletedWithoutFinalFareReturns502() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8083");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PricingClient client = new PricingClient(builder.build());

        String malformed = """
                {
                  "decisionId": "DP-1",
                  "status": "COMPLETED",
                  "reasons": [],
                  "ruleVersion": "1.0.0",
                  "rulesFired": 2,
                  "executionTimeMs": 5,
                  "correlationId": "corr-p1",
                  "currency": "INR",
                  "finalFare": null
                }
                """;

        server.expect(requestTo("http://localhost:8083/api/v1/pricing/quotes"))
                .andExpect(header("X-Correlation-Id", "corr-p1"))
                .andRespond(withSuccess(malformed, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.getQuote(new PricingQuoteRequest("F001", "ECONOMY", 2), "corr-p1"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_GATEWAY));

        server.verify();
    }

    @Test
    void bookingDecision503MapsTo503() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:9094");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BookingDecisionClient client = new BookingDecisionClient(builder.build());

        server.expect(requestTo("http://localhost:9094/api/v1/decisions/bookings/approval"))
                .andExpect(header("X-Correlation-Id", "corr-d1"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> client.evaluateBooking(
                new BookingApprovalRequest("B001", "ELIGIBLE", "APPROVED", "COMPLETED", new BigDecimal("9975.00")),
                "corr-d1"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

        server.verify();
    }
}
