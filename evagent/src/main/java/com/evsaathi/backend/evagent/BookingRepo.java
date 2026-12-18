package com.evsaathi.backend.evagent;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface BookingRepo extends JpaRepository<Booking, Long> {

    List<Booking> findByUserIdOrderByBookingDateDesc(Long userId);

    List<Booking> findByStationIdOrderByBookingDateDesc(Long stationId);

    List<Booking> findByStationIdAndBookingDateAndStatus(
            Long stationId, LocalDate bookingDate, String status);

    boolean existsByStationIdAndBookingDateAndSlotAndStatus(
            Long stationId, LocalDate bookingDate, String slot, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select booking from Booking booking where booking.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    Optional<Booking> findByPaymentTransactionId(Long paymentTransactionId);

    Optional<Booking> findFirstByUserIdAndStationIdAndStatusOrderByBookingDateDescIdDesc(
            Long userId, Long stationId, String status);
}
