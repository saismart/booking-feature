package com.qualizeal.bookingdecisionservice.ruleunits;

import com.qualizeal.bookingdecisionservice.models.BookingDecision;
import org.drools.ruleunits.api.RuleUnitInstance;
import org.drools.ruleunits.api.RuleUnitProvider;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class BookingRuleUnitTest {

    static Stream<Arguments> bookingDecisionCases() {
        return Stream.of(
                // Golden approval
                Arguments.of("ELIGIBLE", "APPROVED", "COMPLETED", new BigDecimal("9975.00"), "APPROVED", null),
                // BRB001: customer rejected / not evaluated
                Arguments.of("INELIGIBLE", "NOT_EVALUATED", "NOT_EVALUATED", null, "REJECTED", "Customer"),
                Arguments.of("NOT_EVALUATED", "NOT_EVALUATED", "NOT_EVALUATED", null, "REJECTED", "Customer"),
                // BRB002: flight rejected / not evaluated
                Arguments.of("ELIGIBLE", "REJECTED", "NOT_EVALUATED", null, "REJECTED", "Flight"),
                Arguments.of("ELIGIBLE", "NOT_EVALUATED", "NOT_EVALUATED", null, "REJECTED", "Flight"),
                // BRB003: pricing rejected / not evaluated / null or non-positive fare
                Arguments.of("ELIGIBLE", "APPROVED", "REJECTED", null, "REJECTED", "Pricing"),
                Arguments.of("ELIGIBLE", "APPROVED", "NOT_EVALUATED", null, "REJECTED", "Pricing"),
                Arguments.of("ELIGIBLE", "APPROVED", "COMPLETED", null, "REJECTED", "fare"),
                Arguments.of("ELIGIBLE", "APPROVED", "COMPLETED", BigDecimal.ZERO, "REJECTED", "fare"),
                Arguments.of("ELIGIBLE", "APPROVED", "COMPLETED", new BigDecimal("-10.00"), "REJECTED", "fare")
        );
    }

    @ParameterizedTest
    @MethodSource("bookingDecisionCases")
    void evaluatesMutuallyExclusiveRuleAndFiresOnce(
            String customerStatus,
            String flightStatus,
            String pricingStatus,
            BigDecimal finalFare,
            String expectedStatus,
            String expectedReasonFragment) {

        BookingDecision fact = new BookingDecision();
        fact.setBookingId("B-TEST");
        fact.setCustomerStatus(customerStatus);
        fact.setFlightStatus(flightStatus);
        fact.setPricingStatus(pricingStatus);
        fact.setFinalFare(finalFare);
        fact.setStatus("PENDING");

        BookingRuleUnit unit = new BookingRuleUnit();
        unit.getBookings().add(fact);

        int rulesFired;
        try (RuleUnitInstance<BookingRuleUnit> instance =
                     RuleUnitProvider.get().createRuleUnitInstance(unit)) {
            rulesFired = instance.fire();
        }

        assertThat(rulesFired).isEqualTo(1);
        assertThat(fact.getStatus()).isEqualTo(expectedStatus);

        if (expectedReasonFragment == null) {
            assertThat(fact.getReasons()).isEmpty();
        } else {
            assertThat(fact.getReasons()).hasSize(1);
            assertThat(fact.getReasons().getFirst())
                    .containsIgnoringCase(expectedReasonFragment);
        }
    }
}
