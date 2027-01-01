package com.qualizeal.bookingservice.services;

import com.qualizeal.bookingservice.clients.BookingOrchestratorClient;
import com.qualizeal.bookingservice.dtos.BookingEvaluationResponse;
import com.qualizeal.bookingservice.dtos.BookingOutcome;
import com.qualizeal.bookingservice.dtos.BookingRequest;
import com.qualizeal.bookingservice.dtos.BookingResponse;
import com.qualizeal.bookingservice.dtos.SubdecisionRef;
import com.qualizeal.bookingservice.entities.Booking;
import com.qualizeal.bookingservice.repositories.BookingRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingService {

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_PROCESSING = "PROCESSING";
    private static final String STATUS_APPROVED = "APPROVED";
    private static final String STATUS_REJECTED = "REJECTED";
    private static final String STATUS_FAILED = "FAILED";

    private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<SubdecisionRef>> SUBDECISION_LIST_TYPE = new TypeReference<>() {};

    private final BookingRepository repository;
    private final BookingOrchestratorClient orchestratorClient;
    private final ObjectMapper objectMapper;
    private final PlatformTransactionManager transactionManager;
    private final EntityManager entityManager;

    public BookingOutcome createBooking(BookingRequest request, String correlationId) {
        String effectiveCorrelationId = (correlationId == null || correlationId.isBlank())
                ? UUID.randomUUID().toString()
                : correlationId;
        String fingerprint = PayloadFingerprintUtil.compute(request);

        // Phase 1: Atomically claim bookingId via DB primary key uniqueness (short REQUIRES_NEW txn)
        boolean claimed = tryClaimBooking(request, fingerprint, effectiveCorrelationId);
        if (!claimed) {
            return handleExistingBooking(request.bookingId(), fingerprint);
        }

        // Phase 2: Call orchestrator outside any DB transaction
        BookingEvaluationResponse evaluation;
        try {
            evaluation = orchestratorClient.evaluate(request, effectiveCorrelationId);
        } catch (RuntimeException ex) {
            // Release retryable claim so the same bookingId can be retried after dependency recovery
            releaseClaimSafely(request.bookingId(), effectiveCorrelationId);
            throw ex;
        }

        // Phase 3: Persist terminal outcome in a short DB transaction
        Booking saved = completeBookingInTransaction(request.bookingId(), evaluation);
        int status = STATUS_APPROVED.equals(saved.getStatus()) ? HttpStatus.CREATED.value() : 422;

        log.info("Booking persisted: bookingId={}, status={}, amount={}, currency={}, decisionId={}, correlationId={}",
                saved.getBookingId(), saved.getStatus(), saved.getAmount(), saved.getCurrency(),
                saved.getDecisionId(), saved.getCorrelationId());

        return new BookingOutcome(toResponse(saved), status);
    }

    public BookingResponse getBooking(String bookingId) {
        Booking booking = repository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        return toResponse(booking);
    }

    /**
     * Completes a claimed booking row inside a transaction.
     * Designed as the single transactional hook so P09 can update the job status in the same transaction.
     */
    public Booking completeBookingInTransaction(String bookingId, BookingEvaluationResponse evaluation) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
        return tx.execute(status -> {
            Booking booking = repository.findById(bookingId)
                    .orElseThrow(() -> new IllegalStateException("Claimed booking missing: " + bookingId));

            booking.setStatus(evaluation.status());
            booking.setCustomerStatus(evaluation.customerStatus());
            booking.setFlightStatus(evaluation.flightStatus());
            booking.setPricingStatus(evaluation.pricingStatus());
            booking.setAmount(evaluation.finalFare());
            booking.setCurrency(evaluation.currency());
            booking.setDecisionId(evaluation.decisionId());
            booking.setRuleVersion(evaluation.ruleVersion());
            booking.setCorrelationId(evaluation.correlationId());
            booking.setRulesFired(evaluation.rulesFired());
            booking.setExecutionTimeMs(evaluation.executionTimeMs());
            booking.setReasonsJson(toJson(evaluation.reasons() == null ? List.of() : evaluation.reasons()));
            booking.setSubdecisionsJson(toJson(evaluation.subdecisions() == null ? List.of() : evaluation.subdecisions()));
            booking.setUpdatedAt(Instant.now());

            return repository.saveAndFlush(booking);
        });
    }

    private boolean tryClaimBooking(BookingRequest request, String fingerprint, String correlationId) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            tx.executeWithoutResult(status -> {
                Instant now = Instant.now();
                Booking claim = new Booking();
                claim.setBookingId(request.bookingId());
                claim.setCustomerId(request.customerId());
                claim.setFlightId(request.flightId());
                claim.setFlightClass(request.flightClass());
                claim.setSeats(request.seats());
                claim.setPayloadFingerprint(fingerprint);
                claim.setStatus(STATUS_PROCESSING);
                claim.setCorrelationId(correlationId);
                claim.setReasonsJson("[]");
                claim.setSubdecisionsJson("[]");
                claim.setCreatedAt(now);
                claim.setUpdatedAt(now);
                entityManager.persist(claim);
                entityManager.flush();
            });
            return true;
        } catch (DataIntegrityViolationException | PersistenceException ex) {
            log.debug("Booking claim already exists for bookingId={}", request.bookingId());
            return false;
        }
    }

    private BookingOutcome handleExistingBooking(String bookingId, String fingerprint) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setReadOnly(true);

        Booking existing = tx.execute(status -> repository.findById(bookingId).orElse(null));
        if (existing == null) {
            // Concurrent claim was just released on technical failure
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Concurrent booking claim changed state; please retry");
        }

        if (!existing.getPayloadFingerprint().equals(fingerprint)) {
            log.warn("Idempotency conflict for bookingId={}: payload fingerprint mismatch", bookingId);
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Booking ID already used with a different request payload");
        }

        return switch (existing.getStatus()) {
            case STATUS_APPROVED -> {
                log.info("Idempotent replay for bookingId={}, returning original APPROVED (201)", bookingId);
                yield new BookingOutcome(toResponse(existing), HttpStatus.CREATED.value());
            }
            case STATUS_REJECTED -> {
                log.info("Idempotent replay for bookingId={}, returning original REJECTED (422)", bookingId);
                yield new BookingOutcome(toResponse(existing), 422);
            }
            case STATUS_PENDING -> {
                log.info("Duplicate request for async PENDING bookingId={}, returning 202", bookingId);
                yield new BookingOutcome(toResponse(existing), HttpStatus.ACCEPTED.value());
            }
            case STATUS_PROCESSING -> {
                log.warn("In-flight duplicate request for bookingId={}, returning 409", bookingId);
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Booking request is already being processed");
            }
            case STATUS_FAILED -> {
                log.warn("Duplicate request for FAILED bookingId={}, returning 409", bookingId);
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Booking previously failed technical processing");
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Unexpected stored booking status: " + existing.getStatus());
        };
    }

    private void releaseClaimSafely(String bookingId, String correlationId) {
        try {
            TransactionTemplate tx = new TransactionTemplate(transactionManager);
            tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            tx.executeWithoutResult(status -> {
                int deleted = repository.releaseClaim(bookingId, correlationId);
                log.info("Released retryable booking claim for bookingId={}, correlationId={}, deletedRows={}",
                        bookingId, correlationId, deleted);
            });
        } catch (RuntimeException releaseEx) {
            log.error("Failed to release booking claim for bookingId={}, correlationId={}",
                    bookingId, correlationId, releaseEx);
        }
    }

    private BookingResponse toResponse(Booking b) {
        return new BookingResponse(
                b.getBookingId(),
                b.getCustomerId(),
                b.getFlightId(),
                b.getFlightClass(),
                b.getSeats(),
                b.getStatus(),
                b.getCustomerStatus(),
                b.getFlightStatus(),
                b.getPricingStatus(),
                b.getCurrency(),
                b.getAmount(),
                b.getRuleVersion(),
                b.getDecisionId(),
                b.getCorrelationId(),
                fromJson(b.getReasonsJson(), STRING_LIST_TYPE, List.of()),
                b.getRulesFired(),
                b.getExecutionTimeMs(),
                fromJson(b.getSubdecisionsJson(), SUBDECISION_LIST_TYPE, List.of()),
                b.getCreatedAt(),
                b.getUpdatedAt()
        );
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Failed to serialize JSON audit field", ex);
        }
    }

    private <T> T fromJson(String json, TypeReference<T> type, T fallback) {
        if (json == null || json.isBlank()) {
            return fallback;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (JacksonException ex) {
            log.warn("Failed to deserialize JSON audit field, using fallback", ex);
            return fallback;
        }
    }
}
