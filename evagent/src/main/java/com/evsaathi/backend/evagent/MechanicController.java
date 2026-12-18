package com.evsaathi.backend.evagent;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/mechanics")
public class MechanicController {

    private final MechanicRepo mechanicRepo;

    public MechanicController(MechanicRepo mechanicRepo) {
        this.mechanicRepo = mechanicRepo;
    }

    @GetMapping
    public List<Mechanic> getMechanics(@RequestParam(required = false) String city) {
        return city == null || city.isBlank()
                ? mechanicRepo.findAll()
                : mechanicRepo.findByCityContainingIgnoreCase(city.trim());
    }

    @GetMapping("/nearby")
    public ResponseEntity<?> getNearbyMechanics(
            @RequestParam double lat,
            @RequestParam double lng) {
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            return ResponseEntity.badRequest().body(Map.of("message", "Invalid coordinates."));
        }

        List<Map<String, Object>> nearby = mechanicRepo.findAll().stream()
                .map(mechanic -> {
                    double distance = distanceKm(lat, lng, mechanic.getLatitude(), mechanic.getLongitude());
                    return Map.<String, Object>of(
                            "id", mechanic.getId(),
                            "name", mechanic.getName(),
                            "city", mechanic.getCity(),
                            "phone", mechanic.getPhone(),
                            "services", mechanic.getServices(),
                            "latitude", mechanic.getLatitude(),
                            "longitude", mechanic.getLongitude(),
                            "distanceKm", Math.round(distance * 10.0) / 10.0);
                })
                .sorted(Comparator.comparingDouble(mechanic -> (double) mechanic.get("distanceKm")))
                .toList();

        return ResponseEntity.ok(nearby);
    }

    private double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
