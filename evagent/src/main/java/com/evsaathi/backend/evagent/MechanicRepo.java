package com.evsaathi.backend.evagent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MechanicRepo extends JpaRepository<Mechanic, Long> {
    List<Mechanic> findByCityContainingIgnoreCase(String city);
}
