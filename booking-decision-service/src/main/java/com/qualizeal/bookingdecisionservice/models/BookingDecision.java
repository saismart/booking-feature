package com.qualizeal.bookingdecisionservice.models;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BookingDecision {

    private String bookingId;
    private String customerStatus;
    private String flightStatus;
    private String pricingStatus;
    private BigDecimal finalFare;

    private String status = "PENDING";
    private List<String> reasons = new ArrayList<>();
}
