package com.evsaathi.backend.evagent;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ChargingSessionRepo extends JpaRepository<ChargingSession, Long> {
    Optional<ChargingSession> findByBookingId(Long bookingId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from ChargingSession session where session.id = :id")
    Optional<ChargingSession> findByIdForUpdate(@Param("id") Long id);
}
