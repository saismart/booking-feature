package com.qualizeal.bookingservice.controllers;

import com.qualizeal.bookingservice.clients.BookingOrchestratorClient;
import com.qualizeal.bookingservice.dtos.BookingEvaluationResponse;
import com.qualizeal.bookingservice.dtos.BookingRequest;
import com.qualizeal.bookingservice.dtos.SubdecisionRef;
import com.qualizeal.bookingservice.entities.Booking;
import com.qualizeal.bookingservice.repositories.BookingRepository;
import com.qualizeal.bookingservice.services.BookingService;
import com.qualizeal.bookingservice.services.PayloadFingerprintUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BookingServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookingRepository repository;

    @Autowired
    private BookingService bookingService;

    @MockitoBean
    private BookingOrchestratorClient orchestratorClient;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        reset(orchestratorClient);
    }

    @Test
    void goldenBookingPersistsApprovedAndReplaysIdempotently() throws Exception {
        when(orchestratorClient.evaluate(any(), any())).thenReturn(approvedEvaluation("B001", "corr-001"));

        String payload = """
                {
                  "bookingId": "B001",
                  "customerId": "C001",
                  "flightId": "F001",
                  "flightClass": "ECONOMY",
                  "seats": 2
                }
                """;

        // First request -> 201 APPROVED
        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Correlation-Id", "corr-001")
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-Id", "corr-001"))
                .andExpect(jsonPath("$.bookingId").value("B001"))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.finalFare").value(9975.00))
                .andExpect(jsonPath("$.decisionId").value("DB-1"))
                .andExpect(jsonPath("$.subdecisions.length()").value(3));

        // Replay same input -> original 201 APPROVED, no second orchestrator call
        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Correlation-Id", "corr-replay")
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingId").value("B001"))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.decisionId").value("DB-1"));

        assertThat(repository.count()).isEqualTo(1);
        verify(orchestratorClient, times(1)).evaluate(any(), any());
    }

    @Test
    void flightRejectedReturns422AndPersistsSingleRow() throws Exception {
        BookingEvaluationResponse rejected = new BookingEvaluationResponse(
                "B003", "REJECTED", "ELIGIBLE", "REJECTED", "NOT_EVALUATED",
                null, null, "1.0.0", "DB-3", "corr-003",
                List.of("Flight availability not approved (status: REJECTED)"), 1, 4,
                List.of(
                        new SubdecisionRef("customer", "DC-1", "1.0.0"),
                        new SubdecisionRef("flight", "DF-3", "1.0.0")
                )
        );
        when(orchestratorClient.evaluate(any(), any())).thenReturn(rejected);

        String payload = """
                {
                  "bookingId": "B003",
                  "customerId": "C001",
                  "flightId": "F002",
                  "flightClass": "ECONOMY",
                  "seats": 4
                }
                """;

        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Correlation-Id", "corr-003")
                        .content(payload))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.flightStatus").value("REJECTED"))
                .andExpect(jsonPath("$.pricingStatus").value("NOT_EVALUATED"))
                .andExpect(jsonPath("$.finalFare").isEmpty());

        assertThat(repository.count()).isEqualTo(1);

        // GET retrieves persisted REJECTED outcome
        mockMvc.perform(get("/api/v1/bookings/B003"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.subdecisions.length()").value(2));
    }

    @Test
    void conflictingPayloadForExistingBookingIdReturns409AndLeavesOriginalUnchanged() throws Exception {
        when(orchestratorClient.evaluate(any(), any())).thenReturn(approvedEvaluation("B001", "corr-001"));

        String original = """
                {
                  "bookingId": "B001",
                  "customerId": "C001",
                  "flightId": "F001",
                  "flightClass": "ECONOMY",
                  "seats": 2
                }
                """;
        String modified = """
                {
                  "bookingId": "B001",
                  "customerId": "C001",
                  "flightId": "F001",
                  "flightClass": "ECONOMY",
                  "seats": 5
                }
                """;

        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(original))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modified))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        Booking persisted = repository.findById("B001").orElseThrow();
        assertThat(persisted.getSeats()).isEqualTo(2);
        assertThat(persisted.getAmount()).isEqualByComparingTo("9975.00");
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void dependencyFailure503ReleasesClaimAndAllowsRetry() throws Exception {
        when(orchestratorClient.evaluate(any(), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Orchestrator down"))
                .thenReturn(approvedEvaluation("B006", "corr-retry"));

        String payload = """
                {
                  "bookingId": "B006",
                  "customerId": "C001",
                  "flightId": "F001",
                  "flightClass": "ECONOMY",
                  "seats": 2
                }
                """;

        // First call fails with 503 and does NOT persist terminal row
        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Correlation-Id", "corr-fail")
                        .content(payload))
                .andExpect(status().isServiceUnavailable());

        assertThat(repository.count()).isZero();

        // Retry after recovery succeeds with 201 APPROVED
        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Correlation-Id", "corr-retry")
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void existingAsyncPendingBookingReturns202() throws Exception {
        BookingRequest req = new BookingRequest("B010", "C001", "F001", "ECONOMY", 2);
        Instant now = Instant.now();
        Booking pending = new Booking();
        pending.setBookingId("B010");
        pending.setCustomerId("C001");
        pending.setFlightId("F001");
        pending.setFlightClass("ECONOMY");
        pending.setSeats(2);
        pending.setPayloadFingerprint(PayloadFingerprintUtil.compute(req));
        pending.setStatus("PENDING");
        pending.setReasonsJson("[]");
        pending.setSubdecisionsJson("[]");
        pending.setCreatedAt(now);
        pending.setUpdatedAt(now);
        repository.saveAndFlush(pending);

        String payload = """
                {
                  "bookingId": "B010",
                  "customerId": "C001",
                  "flightId": "F001",
                  "flightClass": "ECONOMY",
                  "seats": 2
                }
                """;

        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"));

        mockMvc.perform(get("/api/v1/bookings/B010"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void unknownBookingIdReturns404() throws Exception {
        mockMvc.perform(get("/api/v1/bookings/UNKNOWN-999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void concurrentDuplicateRequestsClaimOnlyOnce() throws Exception {
        AtomicInteger callCount = new AtomicInteger();
        when(orchestratorClient.evaluate(any(), any())).thenAnswer(inv -> {
            callCount.incrementAndGet();
            Thread.sleep(150);
            return approvedEvaluation("B-CONC", inv.getArgument(1));
        });

        BookingRequest request = new BookingRequest("B-CONC", "C001", "F001", "ECONOMY", 2);
        CountDownLatch start = new CountDownLatch(1);
        List<Integer> statuses = new ArrayList<>();

        try (ExecutorService executor = Executors.newFixedThreadPool(4)) {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                String corr = "corr-conc-" + i;
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        return bookingService.createBooking(request, corr).httpStatus();
                    } catch (ResponseStatusException ex) {
                        return ex.getStatusCode().value();
                    }
                }));
            }
            start.countDown();
            for (Future<Integer> future : futures) {
                statuses.add(future.get());
            }
        }

        assertThat(callCount.get()).isEqualTo(1);
        assertThat(repository.count()).isEqualTo(1);
        assertThat(statuses).contains(201);
        assertThat(statuses).allMatch(code -> code == 201 || code == 409);
    }

    private BookingEvaluationResponse approvedEvaluation(String bookingId, String correlationId) {
        return new BookingEvaluationResponse(
                bookingId, "APPROVED", "ELIGIBLE", "APPROVED", "COMPLETED",
                "INR", new BigDecimal("9975.00"), "1.0.0", "DB-1", correlationId,
                List.of(), 1, 8,
                List.of(
                        new SubdecisionRef("customer", "DC-1", "1.0.0"),
                        new SubdecisionRef("flight", "DF-1", "1.0.0"),
                        new SubdecisionRef("pricing", "DP-1", "1.0.0")
                )
        );
    }
}
