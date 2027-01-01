package com.qualizeal.bookingorchestrator.clients;

import com.qualizeal.bookingorchestrator.configurations.CorrelationIdFilter;
import com.qualizeal.bookingorchestrator.dtos.DecisionEnvelope;
import com.qualizeal.bookingorchestrator.dtos.FlightAvailabilityRequest;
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

import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class FlightClient {

    private static final Set<String> VALID_STATUSES = Set.of("APPROVED", "REJECTED");

    private final RestClient flightRestClient;

    public Optional<DecisionEnvelope> checkAvailability(FlightAvailabilityRequest request, String correlationId) {
        log.info("Calling Flight Service for flightId={}, class={}, seats={}, correlationId={}",
                request.flightId(), request.flightClass(), request.seats(), correlationId);
        DecisionEnvelope response;
        try {
            response = flightRestClient.post()
                    .uri("/api/v1/flights/availability")
                    .header(CorrelationIdFilter.CORRELATION_ID_HEADER, correlationId)
                    .body(request)
                    .retrieve()
                    .body(DecisionEnvelope.class);
        } catch (HttpClientErrorException.NotFound ex) {
            log.warn("Flight not found (404) for flightId={}, treating as business REJECTED", request.flightId());
            return Optional.empty();
        } catch (HttpClientErrorException ex) {
            log.error("Flight Service returned unexpected client error {} for flightId={}", ex.getStatusCode(), request.flightId());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unexpected flight service response", ex);
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            log.error("Flight Service unavailable for flightId={}", request.flightId(), ex);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Flight service unavailable", ex);
        } catch (RestClientException ex) {
            log.error("Failed to read Flight Service response for flightId={}", request.flightId(), ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Malformed flight service response", ex);
        }

        if (response == null
                || response.status() == null
                || !VALID_STATUSES.contains(response.status())
                || response.decisionId() == null
                || response.decisionId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Malformed flight service response");
        }

        log.info("Flight Service response: flightId={}, status={}, decisionId={}",
                request.flightId(), response.status(), response.decisionId());
        return Optional.of(response);
    }
}
