# Booking Decision Service (P06)

Independent Drools 10.1.0 Rule Unit microservice that evaluates aggregate booking approval from customer, flight, and pricing decision statuses.

- **Port:** `9094`
- **Database:** None (stateless, request-scoped Rule Unit)
- **Endpoint:** `POST /api/v1/decisions/bookings/approval`
- **Health:** `GET /actuator/health`
- **OpenAPI:** `GET /swagger-ui.html`

## Prerequisites
- Java 21
- Maven (or included `./mvnw` / `mvnw.cmd`)

## Build & Test
```powershell
.\mvnw.cmd clean verify
```

## Run
```powershell
.\mvnw.cmd spring-boot:run
```

## API Example

### Request (Golden Approval)
```powershell
$body = @{
  bookingId      = "B001"
  customerStatus = "ELIGIBLE"
  flightStatus   = "APPROVED"
  pricingStatus  = "COMPLETED"
  finalFare      = 9975.00
} | ConvertTo-Json

Invoke-RestMethod -Uri "http://localhost:9094/api/v1/decisions/bookings/approval" `
  -Method Post -ContentType "application/json" `
  -Headers @{"X-Correlation-Id" = "corr-001"} -Body $body
```

### Expected Response (HTTP 200)
```json
{
  "decisionId": "<uuid>",
  "status": "APPROVED",
  "reasons": [],
  "ruleVersion": "1.0.0",
  "rulesFired": 1,
  "executionTimeMs": 8,
  "correlationId": "corr-001"
}
```

## Rules (`booking-unit.drl`)
All rules match `status == "PENDING"` with mutually exclusive conditions so exactly **1 rule fires** per evaluation:
- **BRB001:** `customerStatus != "ELIGIBLE"` → `REJECTED`
- **BRB002:** `customerStatus == "ELIGIBLE"` and `flightStatus != "APPROVED"` → `REJECTED`
- **BRB003:** `customerStatus == "ELIGIBLE"`, `flightStatus == "APPROVED"`, and `pricingStatus != "COMPLETED"` or `finalFare == null` or `finalFare <= 0` → `REJECTED`
- **BRB004:** `customerStatus == "ELIGIBLE"`, `flightStatus == "APPROVED"`, `pricingStatus == "COMPLETED"`, and `finalFare > 0` → `APPROVED`

## Validation & Design Notes
- `customerStatus`, `flightStatus`, and `pricingStatus` are strict enums (including `NOT_EVALUATED`); arbitrary strings return HTTP `400`.
- Valid evaluations (both `APPROVED` and `REJECTED`) return HTTP `200`.
- Each request creates and closes its own `RuleUnitInstance` using try-with-resources; no persistence or network calls happen inside rule RHS.
- `X-Correlation-Id` is propagated (or generated if missing) in headers, response body, and MDC logs.
