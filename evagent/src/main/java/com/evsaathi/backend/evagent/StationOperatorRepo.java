package com.evsaathi.backend.evagent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StationOperatorRepo extends JpaRepository<StationOperator, Long> {
    Optional<StationOperator> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByStationId(Long stationId);
    List<StationOperator> findByStatusOrderByIdAsc(String status);
}
