package com.qualizeal.bookingorchestrator.clients;

import com.qualizeal.bookingorchestrator.configurations.CorrelationIdFilter;
import com.qualizeal.bookingorchestrator.dtos.CustomerApiResponse;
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
public class CustomerClient {

    private static final Set<String> VALID_STATUSES = Set.of("ELIGIBLE", "INELIGIBLE");

    private final RestClient customerRestClient;

    public Optional<CustomerApiResponse> getCustomer(String customerId, String correlationId) {
        log.info("Calling Customer Service for customerId={}, correlationId={}", customerId, correlationId);
        CustomerApiResponse response;
        try {
            response = customerRestClient.get()
                    .uri("/api/v1/customers/{customerId}", customerId)
                    .header(CorrelationIdFilter.CORRELATION_ID_HEADER, correlationId)
                    .retrieve()
                    .body(CustomerApiResponse.class);
        } catch (HttpClientErrorException.NotFound ex) {
            log.warn("Customer not found (404) for customerId={}, treating as INELIGIBLE policy input", customerId);
            return Optional.empty();
        } catch (HttpClientErrorException ex) {
            log.error("Customer Service returned unexpected client error {} for customerId={}", ex.getStatusCode(), customerId);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unexpected customer service response", ex);
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            log.error("Customer Service unavailable for customerId={}", customerId, ex);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Customer service unavailable", ex);
        } catch (RestClientException ex) {
            log.error("Failed to read Customer Service response for customerId={}", customerId, ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Malformed customer service response", ex);
        }

        if (response == null || response.status() == null || !VALID_STATUSES.contains(response.status())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Malformed customer service response: invalid status");
        }

        log.info("Customer Service response: customerId={}, status={}, decisionId={}",
                customerId, response.status(), response.decisionId());
        return Optional.of(response);
    }
}
