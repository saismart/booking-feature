package com.qualizeal.bookingorchestrator.clients;

import com.qualizeal.bookingorchestrator.configurations.CorrelationIdFilter;
import com.qualizeal.bookingorchestrator.dtos.PricingDecisionResponse;
import com.qualizeal.bookingorchestrator.dtos.PricingQuoteRequest;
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
import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class PricingClient {

    private static final Set<String> VALID_STATUSES = Set.of("COMPLETED", "REJECTED");

    private final RestClient pricingRestClient;

    public Optional<PricingDecisionResponse> getQuote(PricingQuoteRequest request, String correlationId) {
        log.info("Calling Pricing Service for flightId={}, class={}, seats={}, correlationId={}",
                request.flightId(), request.flightClass(), request.seats(), correlationId);
        PricingDecisionResponse response;
        try {
            response = pricingRestClient.post()
                    .uri("/api/v1/pricing/quotes")
                    .header(CorrelationIdFilter.CORRELATION_ID_HEADER, correlationId)
                    .body(request)
                    .retrieve()
                    .body(PricingDecisionResponse.class);
        } catch (HttpClientErrorException.NotFound ex) {
            log.warn("Fare not found (404) for flightId={}, class={}, treating as pricing REJECTED",
                    request.flightId(), request.flightClass());
            return Optional.empty();
        } catch (HttpClientErrorException ex) {
            log.error("Pricing Service returned unexpected client error {} for flightId={}", ex.getStatusCode(), request.flightId());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unexpected pricing service response", ex);
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            log.error("Pricing Service unavailable for flightId={}", request.flightId(), ex);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Pricing service unavailable", ex);
        } catch (RestClientException ex) {
            log.error("Failed to read Pricing Service response for flightId={}", request.flightId(), ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Malformed pricing service response", ex);
        }

        if (response == null
                || response.status() == null
                || !VALID_STATUSES.contains(response.status())
                || response.decisionId() == null
                || response.decisionId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Malformed pricing service response");
        }

        if ("COMPLETED".equals(response.status())
                && (response.currency() == null
                || response.currency().isBlank()
                || response.finalFare() == null
                || response.finalFare().compareTo(BigDecimal.ZERO) <= 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Malformed pricing service response: missing currency or invalid finalFare on COMPLETED");
        }

        log.info("Pricing Service response: flightId={}, status={}, finalFare={}, decisionId={}",
                request.flightId(), response.status(), response.finalFare(), response.decisionId());
        return Optional.of(response);
    }
}
