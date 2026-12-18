package com.evsaathi.backend.evagent;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface StationRepo
        extends JpaRepository<Station, Long> {

    List<Station> findByCityContainingIgnoreCaseOrAddressContainingIgnoreCase(
            String city, String address);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select station from Station station where station.id = :id")
    Optional<Station> findByIdForUpdate(@Param("id") Long id);

    Optional<Station> findByStationCodeIgnoreCase(String stationCode);
}