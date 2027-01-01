package com.qualizeal.bookingservice.repositories;

import com.qualizeal.bookingservice.entities.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, String> {

    @Modifying
    @Query("DELETE FROM Booking b WHERE b.bookingId = :bookingId AND b.status = 'PROCESSING' AND b.correlationId = :correlationId")
    int releaseClaim(
            @Param("bookingId") String bookingId,
            @Param("correlationId") String correlationId
    );
}
