# Booking Orchestrator (P08)

Coordinates distributed booking decisions across customer, flight, pricing, and booking decision services with short-circuit evaluation and no embedded rule engine.

- **Port:** `8080`
- **Drools dependency:** None
- **Endpoint:** `POST /api/v1/booking-decisions/evaluate`
- **Health:** `GET /actuator/health`
- **OpenAPI:** `GET /swagger-ui.html`

## Prerequisites
- Java 21
- Running downstream services (or mocked URLs via environment variables):
  - Customer Business API (`CUSTOMER_SERVICE_URL`, default `http://localhost:8081`)
  - Flight Business API (`FLIGHT_SERVICE_URL`, default `http://localhost:8082`)
  - Pricing Business API (`PRICING_SERVICE_URL`, default `http://localhost:8083`)
  - Booking Decision API (`BOOKING_DECISION_URL`, default `http://localhost:9094`)

> **Note:** The baseline `customer-service` in the reference repo defaults to port `9095`. Set `CUSTOMER_SERVICE_URL=http://localhost:9095` if running it on its default port.

## Build & Test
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

Invoke-RestMethod -Uri "http://localhost:8080/api/v1/booking-decisions/evaluate" `
  -Method Post -ContentType "application/json" `
  -Headers @{"X-Correlation-Id" = "corr-001"} -Body $body
```

## Orchestration Flow & Design Notes
1. `GET /api/v1/customers/{customerId}` — reads the **stored** customer eligibility decision (`status`, `decisionId`, `ruleVersion`). A `404` is treated as `INELIGIBLE` policy input; `5xx`/timeouts return `503`.
2. If customer is `ELIGIBLE`, calls `POST /api/v1/flights/availability` for a **fresh** flight evaluation. A `404` is treated as business `REJECTED`. Skipped steps stay `NOT_EVALUATED`.
3. If flight is `APPROVED`, calls `POST /api/v1/pricing/quotes` for a **fresh** quote. A `404` is treated as pricing `REJECTED`.
4. Always calls `POST /api/v1/decisions/bookings/approval` (P06) with all statuses (`NOT_EVALUATED` for skipped steps) and nullable `finalFare`.
5. Propagates `X-Correlation-Id` across every outbound call and logs correlated outcomes.
6. Technical failures return `503` (unavailable/timeout/`5xx`) or `502` (malformed response) without producing a final approval or rejection.
7. Client-provided availability or fare values are never accepted.
