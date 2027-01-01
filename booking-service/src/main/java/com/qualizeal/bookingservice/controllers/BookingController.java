package com.qualizeal.bookingservice.controllers;

import com.qualizeal.bookingservice.configurations.CorrelationIdFilter;
import com.qualizeal.bookingservice.dtos.BookingOutcome;
import com.qualizeal.bookingservice.dtos.BookingRequest;
import com.qualizeal.bookingservice.dtos.BookingResponse;
import com.qualizeal.bookingservice.services.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService service;

    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(
            @Valid @RequestBody BookingRequest request,
            @RequestHeader(value = CorrelationIdFilter.CORRELATION_ID_HEADER, required = false) String correlationId) {

        String effectiveCorrelationId = (correlationId != null && !correlationId.isBlank())
                ? correlationId
                : MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY);

        BookingOutcome outcome = service.createBooking(request, effectiveCorrelationId);
        return ResponseEntity.status(outcome.httpStatus()).body(outcome.response());
    }

    @GetMapping("/{bookingId}")
    public ResponseEntity<BookingResponse> getBooking(@PathVariable String bookingId) {
        return ResponseEntity.ok(service.getBooking(bookingId));
    }
}
