package com.qualizeal.bookingservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Persists simulated booking decision outcomes only.
 * APPROVED means decision approval only; no seat allocation or payment confirmation.
 */
@Entity
@Table(name = "bookings")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Booking {

    @Id
    @Column(name = "booking_id", nullable = false, updatable = false, length = 64)
    private String bookingId;

    @Column(name = "customer_id", nullable = false, length = 64)
    private String customerId;

    @Column(name = "flight_id", nullable = false, length = 64)
    private String flightId;

    @Column(name = "flight_class", nullable = false, length = 32)
    private String flightClass;

    @Column(name = "seats", nullable = false)
    private Integer seats;

    @Column(name = "payload_fingerprint", nullable = false, length = 64)
    private String payloadFingerprint;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "customer_status", length = 32)
    private String customerStatus;

    @Column(name = "flight_status", length = 32)
    private String flightStatus;

    @Column(name = "pricing_status", length = 32)
    private String pricingStatus;

    @Column(name = "amount", precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", length = 16)
    private String currency;

    @Column(name = "decision_id", length = 64)
    private String decisionId;

    @Column(name = "rule_version", length = 32)
    private String ruleVersion;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Column(name = "rules_fired")
    private Integer rulesFired;

    @Column(name = "execution_time_ms")
    private Long executionTimeMs;

    @Column(name = "reasons_json", columnDefinition = "TEXT")
    private String reasonsJson;

    @Column(name = "subdecisions_json", columnDefinition = "TEXT")
    private String subdecisionsJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
