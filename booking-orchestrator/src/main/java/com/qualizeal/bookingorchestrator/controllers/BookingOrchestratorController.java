package com.qualizeal.bookingorchestrator.controllers;

import com.qualizeal.bookingorchestrator.configurations.CorrelationIdFilter;
import com.qualizeal.bookingorchestrator.dtos.BookingEvaluationResponse;
import com.qualizeal.bookingorchestrator.dtos.BookingRequest;
import com.qualizeal.bookingorchestrator.services.BookingOrchestrationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/booking-decisions")
@RequiredArgsConstructor
public class BookingOrchestratorController {

    private final BookingOrchestrationService service;

    @PostMapping("/evaluate")
    public ResponseEntity<BookingEvaluationResponse> evaluate(
            @Valid @RequestBody BookingRequest request,
            @RequestHeader(value = CorrelationIdFilter.CORRELATION_ID_HEADER, required = false) String correlationId) {

        String effectiveCorrelationId = (correlationId != null && !correlationId.isBlank())
                ? correlationId
                : MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY);

        return ResponseEntity.ok(service.evaluate(request, effectiveCorrelationId));
    }
}
