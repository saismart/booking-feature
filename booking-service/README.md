# Booking Business Service (P07)

Persists simulated booking decision outcomes in PostgreSQL with atomic claim-based idempotency and no embedded rule engine.

> `APPROVED` means **decision approval only**; no actual seat allocation or payment confirmation is performed.

- **Port:** `8084`
- **Drools dependency:** None
- **Endpoints:**
  - `POST /api/v1/bookings`
  - `GET /api/v1/bookings/{bookingId}`
- **Health:** `GET /actuator/health`
- **OpenAPI:** `GET /swagger-ui.html`

## Prerequisites
- Java 21
- PostgreSQL (default `jdbc:postgresql://localhost:5432/qbookingdb`, override via `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`)
- Booking Orchestrator (`ORCHESTRATOR_BOOKING_URL`, default `http://localhost:8080`)

## Build & Test
Integration tests use H2 in-memory PostgreSQL compatibility mode (`src/test/resources/application.properties`) so no external database is required for tests.
```powershell
.\mvnw.cmd clean verify
```

## Run
```powershell
.\mvnw.cmd spring-boot:run
```

## API Example
```powershell
$body = @{
  bookingId   = "B001"
  customerId  = "C001"
  flightId    = "F001"
  flightClass = "ECONOMY"
  seats       = 2
} | ConvertTo-Json

Invoke-RestMethod -Uri "http://localhost:8084/api/v1/bookings" `
  -Method Post -ContentType "application/json" `
  -Headers @{"X-Correlation-Id" = "corr-001"} -Body $body
```

## HTTP Status Semantics & Idempotency
- **New `APPROVED`:** `201 Created` (1 persisted row)
- **New `REJECTED`:** `422 Unprocessable Content` (1 persisted row)
- **Replay same `bookingId` + same payload:** original `201` / `422` response (orchestrator is **not** called again)
- **Existing async `PENDING`:** `202 Accepted`
- **Conflicting payload or in-flight `PROCESSING` duplicate:** `409 Conflict`
- **Downstream failure / malformed response:** `503` / `502`; no terminal outcome persisted and the retryable `PROCESSING` claim is released so the same `bookingId` can be retried
- **Unknown `GET /api/v1/bookings/{bookingId}`:** `404 Not Found`

## Concurrency & Design Notes
- Idempotency uses a short `REQUIRES_NEW` transaction with `EntityManager.persist()` (explicit `INSERT`, never `merge`) backed by the `bookings.booking_id` primary key constraint, guaranteeing atomic claiming even under concurrent requests.
- The HTTP call to `booking-orchestrator` executes **outside** any database transaction so DB connections are not held during network I/O.
- `payloadFingerprint` is a SHA-256 hash of normalized request fields (`bookingId`, `customerId`, `flightId`, uppercase `flightClass`, `seats`).
- `BookingService.completeBookingInTransaction(...)` uses `PROPAGATION_REQUIRED` so P09's scheduled async worker can update both the booking outcome and job status inside one database transaction.
