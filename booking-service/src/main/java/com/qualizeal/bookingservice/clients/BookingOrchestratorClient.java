package com.qualizeal.bookingservice.clients;

import com.qualizeal.bookingservice.configurations.CorrelationIdFilter;
import com.qualizeal.bookingservice.dtos.BookingEvaluationResponse;
import com.qualizeal.bookingservice.dtos.BookingRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class BookingOrchestratorClient {

    private static final Set<String> VALID_TERMINAL_STATUSES = Set.of("APPROVED", "REJECTED");

    private final RestClient bookingOrchestratorRestClient;

    public BookingEvaluationResponse evaluate(BookingRequest request, String correlationId) {
        log.info("Calling Booking Orchestrator for bookingId={}, correlationId={}",
                request.bookingId(), correlationId);

        BookingEvaluationResponse response;
        try {
            response = bookingOrchestratorRestClient.post()
                    .uri("/api/v1/booking-decisions/evaluate")
                    .header(CorrelationIdFilter.CORRELATION_ID_HEADER, correlationId)
                    .body(request)
                    .retrieve()
                    .body(BookingEvaluationResponse.class);
        } catch (HttpServerErrorException.BadGateway ex) {
            log.error("Booking Orchestrator returned 502 for bookingId={}", request.bookingId(), ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Malformed response from downstream decision chain", ex);
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            log.error("Booking Orchestrator unavailable for bookingId={}", request.bookingId(), ex);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking orchestrator unavailable", ex);
        } catch (HttpClientErrorException ex) {
            log.error("Booking Orchestrator returned unexpected client error {} for bookingId={}",
                    ex.getStatusCode(), request.bookingId());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unexpected orchestrator response", ex);
        } catch (RestClientException ex) {
            log.error("Failed to read Booking Orchestrator response for bookingId={}", request.bookingId(), ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Malformed orchestrator response", ex);
        }

        validateResponse(request.bookingId(), response);

        log.info("Orchestrator response: bookingId={}, status={}, finalFare={}, decisionId={}, correlationId={}",
                response.bookingId(), response.status(), response.finalFare(), response.decisionId(), correlationId);

        return response;
    }

    private void validateResponse(String expectedBookingId, BookingEvaluationResponse response) {
        if (response == null
                || response.status() == null
                || !VALID_TERMINAL_STATUSES.contains(response.status())
                || !expectedBookingId.equals(response.bookingId())
                || response.decisionId() == null
                || response.decisionId().isBlank()
                || response.ruleVersion() == null
                || response.ruleVersion().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Malformed booking orchestrator response");
        }

        if ("APPROVED".equals(response.status())
                && (response.currency() == null
                || response.currency().isBlank()
                || response.finalFare() == null
                || response.finalFare().compareTo(BigDecimal.ZERO) <= 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Malformed booking orchestrator response: missing currency or invalid finalFare on APPROVED");
        }
    }
}
