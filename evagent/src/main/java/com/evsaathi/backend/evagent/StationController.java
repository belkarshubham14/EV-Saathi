package com.evsaathi.backend.evagent;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import java.util.List;

@RestController
@RequestMapping("/api/stations")
public class StationController {

    private final StationRepo repository;

    public StationController(StationRepo repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<Station> getStations(@RequestParam(required = false) String city) {
        return city == null || city.isBlank()
                ? repository.findAll()
                : repository.findByCityContainingIgnoreCaseOrAddressContainingIgnoreCase(
                        city.trim(), city.trim());
    }

    @GetMapping("/search")
    public List<Station> searchStations(
            @RequestParam String city) {

        return repository.findByCityContainingIgnoreCaseOrAddressContainingIgnoreCase(
                city.trim(), city.trim());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Station> getStation(@PathVariable Long id) {
        return repository.findById(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}