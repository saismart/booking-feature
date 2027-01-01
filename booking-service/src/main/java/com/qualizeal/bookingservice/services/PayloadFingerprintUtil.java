package com.qualizeal.bookingservice.services;

import com.qualizeal.bookingservice.dtos.BookingRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class PayloadFingerprintUtil {

    private PayloadFingerprintUtil() {}

    public static String compute(BookingRequest request) {
        String canonical = String.join("|",
                request.bookingId().trim(),
                request.customerId().trim(),
                request.flightId().trim(),
                request.flightClass().trim().toUpperCase(),
                String.valueOf(request.seats())
        );
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }
}
