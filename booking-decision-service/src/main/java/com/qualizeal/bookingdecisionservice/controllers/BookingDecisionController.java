package com.qualizeal.bookingdecisionservice.controllers;

import com.qualizeal.bookingdecisionservice.configurations.CorrelationIdFilter;
import com.qualizeal.bookingdecisionservice.dtos.BookingApprovalRequest;
import com.qualizeal.bookingdecisionservice.dtos.BookingDecisionResponse;
import com.qualizeal.bookingdecisionservice.services.BookingDecisionService;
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
@RequestMapping("/api/v1/decisions/bookings")
@RequiredArgsConstructor
public class BookingDecisionController {

    private final BookingDecisionService service;

    @PostMapping("/approval")
    public ResponseEntity<BookingDecisionResponse> evaluate(
            @Valid @RequestBody BookingApprovalRequest request,
            @RequestHeader(value = CorrelationIdFilter.CORRELATION_ID_HEADER, required = false) String correlationId) {

        String effectiveCorrelationId = (correlationId != null && !correlationId.isBlank())
                ? correlationId
                : MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY);

        return ResponseEntity.ok(service.evaluate(request, effectiveCorrelationId));
    }
}
