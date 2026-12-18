package com.evsaathi.backend.evagent;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface OtpVerificationRepo extends JpaRepository<OtpVerification, Long> {
    Optional<OtpVerification> findTopByBookingIdOrderByCreatedAtDesc(Long bookingId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select otp from OtpVerification otp where otp.id = :id")
    Optional<OtpVerification> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select otp from OtpVerification otp where otp.booking.id = :bookingId and otp.used = false")
    Optional<OtpVerification> findActiveByBookingIdForUpdate(@Param("bookingId") Long bookingId);
}
