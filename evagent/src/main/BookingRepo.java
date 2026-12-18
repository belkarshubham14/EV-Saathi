package com.evsaathi.backend.evagent;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepo
        extends JpaRepository<Booking, Long> {
}
