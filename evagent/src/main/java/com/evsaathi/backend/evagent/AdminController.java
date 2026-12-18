package com.evsaathi.backend.evagent;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserRepo userRepo;
    private final BookingRepo bookingRepo;
    private final StationOperatorRepo stationOperatorRepo;
    private final StationRepo stationRepo;
    private final WalletTransactionRepo walletTransactionRepo;
    private final String adminEmail;

    public AdminController(
            UserRepo userRepo,
            BookingRepo bookingRepo,
            StationOperatorRepo stationOperatorRepo,
            StationRepo stationRepo,
            WalletTransactionRepo walletTransactionRepo,
            @Value("${app.admin.email:}") String adminEmail) {
        this.userRepo = userRepo;
        this.bookingRepo = bookingRepo;
        this.stationOperatorRepo = stationOperatorRepo;
        this.stationRepo = stationRepo;
        this.walletTransactionRepo = walletTransactionRepo;
        this.adminEmail = adminEmail.trim();
    }

    @GetMapping("/dashboard")
    public ResponseEntity<?> getDashboard(Authentication authentication) {
        if (adminEmail.isBlank()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("message", "Admin dashboard is not configured."));
        }
        if (authentication == null || !adminEmail.equalsIgnoreCase(authentication.getName())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Admin access is required."));
        }

        List<Booking> bookings = bookingRepo.findAll().stream()
                .sorted(Comparator.comparing(Booking::getBookingDate).reversed())
                .toList();
        Map<Long, List<Booking>> bookingsByUser = bookings.stream()
                .collect(Collectors.groupingBy(booking -> booking.getUser().getId()));
        List<CustomerSummary> customers = userRepo.findAll().stream()
                .map(user -> {
                    List<Booking> customerBookings = bookingsByUser.getOrDefault(user.getId(), List.of());
                    long confirmedBookings = customerBookings.stream()
                            .filter(booking -> "CONFIRMED".equalsIgnoreCase(booking.getStatus()))
                            .count();
                    return new CustomerSummary(
                            user.getId(),
                            user.getName(),
                            user.getEmail(),
                            user.getPhone(),
                            customerBookings.size(),
                            confirmedBookings);
                })
                .sorted(Comparator.comparing(CustomerSummary::name, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        List<BookingDetails> bookingDetails = bookings.stream()
                .map(booking -> new BookingDetails(
                        booking.getId(),
                        booking.getUser().getName(),
                        booking.getUser().getEmail(),
                        booking.getStation().getName(),
                        booking.getStation().getCity(),
                        booking.getBookingDate(),
                        booking.getSlot(),
                        booking.getVehicle(),
                        booking.getStatus()))
                .toList();
        long confirmedBookings = bookings.stream()
                .filter(booking -> "CONFIRMED".equalsIgnoreCase(booking.getStatus()))
                .count();
        List<com.evsaathi.backend.evagent.Station> stations = stationRepo.findAll();
        long activeStations = stations.stream()
                .filter(station -> station.getAvailableChargers() > 0)
                .count();
        long inactiveStations = stations.size() - activeStations;
        java.math.BigDecimal totalDeposits = walletTransactionRepo.findAll().stream()
                .filter(transaction -> "MONEY_ADDED".equals(transaction.getType())
                        && "SUCCESS".equals(transaction.getStatus()))
                .map(WalletTransaction::getAmount)
                .reduce(java.math.BigDecimal.ZERO.setScale(2), java.math.BigDecimal::add);
        java.math.BigDecimal totalPayments = walletTransactionRepo.findAll().stream()
                .filter(transaction -> "CHARGING_PAYMENT".equals(transaction.getType())
                        && "SUCCESS".equals(transaction.getStatus()))
                .map(WalletTransaction::getAmount)
                .reduce(java.math.BigDecimal.ZERO.setScale(2), java.math.BigDecimal::add);
        List<StationApplication> applications = stationOperatorRepo
                .findByStatusOrderByIdAsc(StationOperator.PENDING)
                .stream()
                .map(operator -> new StationApplication(
                        operator.getId(),
                        operator.getName(),
                        operator.getEmail(),
                        operator.getPhone(),
                        operator.getStation().getId(),
                        operator.getStation().getName(),
                        operator.getStation().getAddress()))
                .toList();

        return ResponseEntity.ok(new DashboardResponse(
                customers.size(),
                bookings.size(),
                confirmedBookings,
                stations.size(),
                activeStations,
                inactiveStations,
                totalDeposits,
                totalPayments,
                customers,
                bookingDetails,
                applications));
    }

    @PutMapping("/station-operators/{id}/approve")
    @Transactional
    public ResponseEntity<?> approveStationOperator(
            @PathVariable Long id,
            Authentication authentication) {
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Admin access is required."));
        }
        StationOperator operator = stationOperatorRepo.findById(id).orElse(null);
        if (operator == null) {
            return ResponseEntity.notFound().build();
        }
        operator.approve();
        stationOperatorRepo.save(operator);
        return ResponseEntity.ok(Map.of(
                "message", "Station account approved.",
                "operatorId", operator.getId(),
                "stationId", operator.getStation().getId()));
    }

    @DeleteMapping("/station-operators/{id}")
    @Transactional
    public ResponseEntity<?> rejectStationOperator(
            @PathVariable Long id,
            Authentication authentication) {
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Admin access is required."));
        }
        StationOperator operator = stationOperatorRepo.findById(id).orElse(null);
        if (operator == null) {
            return ResponseEntity.notFound().build();
        }
        if (!StationOperator.PENDING.equals(operator.getStatus())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("message", "Only pending station requests can be rejected."));
        }
        stationOperatorRepo.delete(operator);
        return ResponseEntity.noContent().build();
    }

    private boolean isAdmin(Authentication authentication) {
        return !adminEmail.isBlank() && authentication != null
                && adminEmail.equalsIgnoreCase(authentication.getName())
                && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    private record CustomerSummary(
            Long id,
            String name,
            String email,
            String phone,
            long totalBookings,
            long confirmedBookings) {
    }

    private record BookingDetails(
            Long id,
            String customerName,
            String customerEmail,
            String stationName,
            String city,
            LocalDate date,
            String slot,
            String vehicle,
            String status) {
    }

    private record DashboardResponse(
            long customerCount,
            long totalBookings,
            long confirmedBookings,
            long totalStations,
            long activeStations,
            long inactiveStations,
            java.math.BigDecimal totalDeposits,
            java.math.BigDecimal totalPayments,
            List<CustomerSummary> customers,
            List<BookingDetails> bookings,
            List<StationApplication> stationApplications) {
    }

    private record StationApplication(
            Long id,
            String name,
            String email,
            String phone,
            Long stationId,
            String stationName,
            String stationAddress) {
    }
}
