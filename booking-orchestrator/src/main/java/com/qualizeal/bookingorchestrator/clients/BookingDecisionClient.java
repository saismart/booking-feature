package com.qualizeal.bookingorchestrator.clients;

import com.qualizeal.bookingorchestrator.configurations.CorrelationIdFilter;
import com.qualizeal.bookingorchestrator.dtos.BookingApprovalRequest;
import com.qualizeal.bookingorchestrator.dtos.DecisionEnvelope;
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

import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class BookingDecisionClient {

    private static final Set<String> VALID_STATUSES = Set.of("APPROVED", "REJECTED");

    private final RestClient bookingDecisionRestClient;

    public DecisionEnvelope evaluateBooking(BookingApprovalRequest request, String correlationId) {
        log.info("Calling Booking Decision API for bookingId={}, customerStatus={}, flightStatus={}, pricingStatus={}, finalFare={}, correlationId={}",
                request.bookingId(), request.customerStatus(), request.flightStatus(),
                request.pricingStatus(), request.finalFare(), correlationId);
        DecisionEnvelope response;
        try {
            response = bookingDecisionRestClient.post()
                    .uri("/api/v1/decisions/bookings/approval")
                    .header(CorrelationIdFilter.CORRELATION_ID_HEADER, correlationId)
                    .body(request)
                    .retrieve()
                    .body(DecisionEnvelope.class);
        } catch (HttpClientErrorException ex) {
            log.error("Booking Decision API returned client error {} for bookingId={}", ex.getStatusCode(), request.bookingId());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unexpected booking decision service response", ex);
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            log.error("Booking Decision API unavailable for bookingId={}", request.bookingId(), ex);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking decision service unavailable", ex);
        } catch (RestClientException ex) {
            log.error("Failed to read Booking Decision API response for bookingId={}", request.bookingId(), ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Malformed booking decision service response", ex);
        }

        if (response == null
                || response.status() == null
                || !VALID_STATUSES.contains(response.status())
                || response.decisionId() == null
                || response.decisionId().isBlank()
                || response.ruleVersion() == null
                || response.ruleVersion().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Malformed booking decision service response");
        }

        log.info("Booking Decision API response: bookingId={}, status={}, decisionId={}, ruleVersion={}",
                request.bookingId(), response.status(), response.decisionId(), response.ruleVersion());
        return response;
    }
}
