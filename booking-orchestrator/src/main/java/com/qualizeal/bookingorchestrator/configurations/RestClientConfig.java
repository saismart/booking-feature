package com.qualizeal.bookingorchestrator.configurations;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Value("${clients.connect-timeout-ms:3000}")
    private int connectTimeoutMs;

    @Value("${clients.read-timeout-ms:10000}")
    private int readTimeoutMs;

    @Bean
    public RestClient customerRestClient(@Value("${clients.customer.url}") String url) {
        return buildClient(url);
    }

    @Bean
    public RestClient flightRestClient(@Value("${clients.flight.url}") String url) {
        return buildClient(url);
    }

    @Bean
    public RestClient pricingRestClient(@Value("${clients.pricing.url}") String url) {
        return buildClient(url);
    }

    @Bean
    public RestClient bookingDecisionRestClient(@Value("${clients.booking-decision.url}") String url) {
        return buildClient(url);
    }

    private RestClient buildClient(String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }
}
