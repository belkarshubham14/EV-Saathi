package com.evsaathi.backend.evagent;

import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/bookings")
@CrossOrigin(origins = "*")
public class BookingController {

    private final BookingRepo bookingRepo;
    private final StationRepo stationRepo;

    public BookingController(
            BookingRepo bookingRepo,
            StationRepo stationRepo) {

        this.bookingRepo = bookingRepo;
        this.stationRepo = stationRepo;
    }

    @PostMapping
    public Booking createBooking(@RequestBody Map<String, String> data) {

        Long stationId = Long.valueOf(data.get("stationId"));

        Station station = stationRepo.findById(stationId)
                .orElseThrow(() ->
                    new RuntimeException("Station not found"));

        if (station.getAvailableChargers() <= 0) {
            throw new RuntimeException("No charger available");
        }

        String name = data.get("customerName");

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name is required");
        }

        LocalDate date = LocalDate.parse(data.get("bookingDate"));
        LocalTime time = LocalTime.parse(data.get("bookingTime"));

        if (date.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Invalid booking date");
        }

        Booking booking = new Booking(
            name,
            station.getId(),
            station.getName(),
            date,
            time,
            "CONFIRMED"
        );

        station.setAvailableChargers(
            station.getAvailableChargers() - 1
        );

        stationRepo.save(station);

        return bookingRepo.save(booking);
    }

    @GetMapping
    public List<Booking> getAllBookings() {
        return bookingRepo.findAll();
    }
}
