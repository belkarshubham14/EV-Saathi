package com.evsaathi.backend.evagent;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/station-portal")
public class StationPortalController {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+?[0-9() -]{8,20}$");

    private final StationOperatorRepo operatorRepo;
    private final BookingRepo bookingRepo;
    private final StationRepo stationRepo;

    public StationPortalController(
            StationOperatorRepo operatorRepo,
            BookingRepo bookingRepo,
            StationRepo stationRepo) {
        this.operatorRepo = operatorRepo;
        this.bookingRepo = bookingRepo;
        this.stationRepo = stationRepo;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<?> getDashboard(Authentication authentication) {
        StationOperator operator = findApprovedOperator(authentication);
        if (operator == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "An approved station account is required."));
        }

        Station station = operator.getStation();
        List<StationBooking> bookings = bookingRepo
                .findByStationIdOrderByBookingDateDesc(station.getId())
                .stream()
                .map(booking -> new StationBooking(
                        booking.getId(),
                        booking.getUser().getName(),
                        booking.getUser().getEmail(),
                        booking.getUser().getPhone(),
                        booking.getBookingDate(),
                        booking.getSlot(),
                        booking.getVehicle(),
                        booking.getStatus()))
                .toList();
        return ResponseEntity.ok(new StationDashboard(
                new StationDetails(
                        station.getId(),
                        station.getName(),
                        station.getCity(),
                        station.getAddress(),
                        station.getContactPhone(),
                        station.getChargerType(),
                        station.getPricePerKwh(),
                        station.getOpeningHours(),
                        station.getAvailableChargers()),
                bookings));
    }

    @PutMapping("/station")
    @Transactional
    public ResponseEntity<?> updateStation(
            @RequestBody StationUpdateRequest data,
            Authentication authentication) {
        StationOperator operator = findApprovedOperator(authentication);
        if (operator == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "An approved station account is required."));
        }
        String contactPhone = trim(data.contactPhone());
        if (data.name() == null || data.name().isBlank()
                || data.address() == null || data.address().isBlank()
                || data.chargerType() == null || data.chargerType().isBlank()
                || data.openingHours() == null || data.openingHours().isBlank()
                || data.pricePerKwh() == null || !Double.isFinite(data.pricePerKwh())
                || data.pricePerKwh() < 0
                || data.availableChargers() == null || data.availableChargers() < 0
                || (!contactPhone.isBlank() && !PHONE_PATTERN.matcher(contactPhone).matches())) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "Enter a station name, address, charger type, valid price, hours, availability, and a valid contact number."));
        }

        Station station = stationRepo.findById(operator.getStation().getId()).orElse(null);
        if (station == null) {
            return ResponseEntity.notFound().build();
        }
        station.updatePartnerDetails(
                data.name().trim(),
                data.address().trim(),
                contactPhone,
                data.chargerType().trim(),
                data.pricePerKwh(),
                data.openingHours().trim(),
                data.availableChargers());
        Station saved = stationRepo.save(station);
        return ResponseEntity.ok(new StationDetails(
                saved.getId(),
                saved.getName(),
                saved.getCity(),
                saved.getAddress(),
                saved.getContactPhone(),
                saved.getChargerType(),
                saved.getPricePerKwh(),
                saved.getOpeningHours(),
                saved.getAvailableChargers()));
    }

    private StationOperator findApprovedOperator(Authentication authentication) {
        if (authentication == null) return null;
        return operatorRepo.findByEmailIgnoreCase(authentication.getName())
                .filter(operator -> StationOperator.APPROVED.equals(operator.getStatus()))
                .orElse(null);
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    public record StationUpdateRequest(
            String name,
            String address,
            String contactPhone,
            String chargerType,
            Double pricePerKwh,
            String openingHours,
            Integer availableChargers) {
    }

    private record StationDetails(
            Long id,
            String name,
            String city,
            String address,
            String contactPhone,
            String chargerType,
            double pricePerKwh,
            String openingHours,
            int availableChargers) {
    }

    private record StationBooking(
            Long id,
            String customerName,
            String customerEmail,
            String customerPhone,
            LocalDate date,
            String slot,
            String vehicle,
            String status) {
    }

    private record StationDashboard(StationDetails station, List<StationBooking> bookings) {
    }
}
