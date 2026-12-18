package com.evsaathi.backend.evagent;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private static final Set<String> AVAILABLE_SLOTS = createAvailableSlots();

    private static Set<String> createAvailableSlots() {
        Set<String> slots = new HashSet<>();
        for (int hour = 0; hour < 24; hour++) {
            String period = hour < 12 ? "AM" : "PM";
            int displayHour = hour % 12 == 0 ? 12 : hour % 12;
            slots.add(displayHour + ":00 " + period);
        }
        return Set.copyOf(slots);
    }

    private final BookingRepo bookingRepo;
    private final StationRepo stationRepo;
    private final UserRepo userRepo;
    private final WalletRepo walletRepo;
    private final WalletTransactionRepo walletTransactionRepo;
    private final WalletRefundRepo walletRefundRepo;

    public BookingController(
            BookingRepo bookingRepo,
            StationRepo stationRepo,
            UserRepo userRepo,
            WalletRepo walletRepo,
            WalletTransactionRepo walletTransactionRepo,
            WalletRefundRepo walletRefundRepo) {
        this.bookingRepo = bookingRepo;
        this.stationRepo = stationRepo;
        this.userRepo = userRepo;
        this.walletRepo = walletRepo;
        this.walletTransactionRepo = walletTransactionRepo;
        this.walletRefundRepo = walletRefundRepo;
    }

    @GetMapping("/slots")
    public ResponseEntity<?> getBookedSlots(
            @RequestParam Long stationId,
            @RequestParam String date) {
        try {
            LocalDate bookingDate = LocalDate.parse(date);
            if (!stationRepo.existsById(stationId)) {
                return ResponseEntity.notFound().build();
            }
            List<String> bookedSlots = bookingRepo
                    .findByStationIdAndBookingDateAndStatus(stationId, bookingDate, "CONFIRMED")
                    .stream()
                    .map(Booking::getSlot)
                    .toList();
            return ResponseEntity.ok(Map.of("bookedSlots", bookedSlots));
        } catch (DateTimeParseException exception) {
            return ResponseEntity.badRequest().body(Map.of("message", "Date must use YYYY-MM-DD format."));
        }
    }

    @PostMapping
    @Transactional
    public ResponseEntity<?> createBooking(
            @RequestBody Map<String, Object> data,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            Authentication authentication) {
        String stationIdText = text(data.get("stationId"));
        String dateText = text(data.get("date"));
        String slot = text(data.get("slot"));
        String vehicle = text(data.get("vehicle"));
        String unitsText = text(data.get("chargingUnits"));

        if (stationIdText == null || dateText == null || slot == null
                || vehicle == null || vehicle.isBlank() || unitsText == null) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "Station, date, time slot, vehicle, and charging units are required."));
        }
        if (!AVAILABLE_SLOTS.contains(slot)) {
            return ResponseEntity.badRequest().body(Map.of("message", "Choose a valid charging time slot."));
        }
        if (idempotencyKey == null || !idempotencyKey.matches("[A-Za-z0-9._:-]{8,80}")) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "A valid Idempotency-Key header is required for wallet payment."));
        }

        try {
            Long stationId = Long.parseLong(stationIdText);
            LocalDate date = LocalDate.parse(dateText);
            BigDecimal chargingUnits = new BigDecimal(unitsText);
            if (chargingUnits.compareTo(BigDecimal.ZERO) <= 0
                    || chargingUnits.compareTo(new BigDecimal("1000")) > 0
                    || chargingUnits.scale() > 2) {
                return ResponseEntity.badRequest().body(Map.of(
                        "message", "Charging units must be greater than zero and have at most two decimals."));
            }
            chargingUnits = chargingUnits.setScale(2, RoundingMode.UNNECESSARY);
            if (date.isBefore(LocalDate.now())) {
                return ResponseEntity.badRequest().body(Map.of("message", "Choose today or a future date."));
            }

            User user = userRepo.findByEmailIgnoreCase(authentication.getName()).orElse(null);
            if (user == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("message", "Please sign in to book a charging slot."));
            }

            Station station = stationRepo.findByIdForUpdate(stationId).orElse(null);
            if (station == null) {
                return ResponseEntity.notFound().build();
            }
            if (station.getAvailableChargers() <= 0) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("message", "No chargers are currently available at this station."));
            }

            BigDecimal amount = BigDecimal.valueOf(station.getPricePerKwh())
                    .multiply(chargingUnits)
                    .setScale(2, RoundingMode.HALF_UP);
            if (amount.compareTo(BigDecimal.ZERO) <= 0
                    || amount.compareTo(new BigDecimal("100000.00")) > 0) {
                return ResponseEntity.badRequest().body(Map.of(
                        "message", "The selected charging amount is invalid."));
            }

            Wallet wallet = walletRepo.findByUserIdForUpdate(user.getId())
                    .orElseGet(() -> walletRepo.save(new Wallet(user)));
            WalletTransaction existing = walletTransactionRepo
                    .findByWalletIdAndIdempotencyKey(wallet.getId(), idempotencyKey)
                    .orElse(null);
            if (existing != null) {
                if (!"CHARGING_PAYMENT".equals(existing.getType())
                        || existing.getAmount().compareTo(amount) != 0) {
                    return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                            "message", "This payment request key has already been used for another payment."));
                }
                if (!"SUCCESS".equals(existing.getStatus())) {
                    return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body(Map.of(
                            "status", "PAYMENT_FAILED",
                            "bookingStatus", "PAYMENT_FAILED",
                            "balance", wallet.getBalance(),
                            "message", "Insufficient wallet balance."));
                }
                return bookingRepo.findByPaymentTransactionId(existing.getId())
                        .map(booking -> ResponseEntity.status(HttpStatus.CREATED).body(toPaidResponse(booking)))
                        .orElseGet(() -> ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                                "message", "The wallet payment exists but booking confirmation is unavailable.")));
            }

            if (bookingRepo.existsByStationIdAndBookingDateAndSlotAndStatus(
                    stationId, date, slot, "CONFIRMED")) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("message", "That time slot has already been booked."));
            }

            if (wallet.getBalance().compareTo(amount) < 0) {
                walletTransactionRepo.save(new WalletTransaction(
                        wallet,
                        "CHARGING_PAYMENT",
                        amount,
                        "FAILED",
                        "Insufficient wallet balance for booking #" + stationId,
                        idempotencyKey));
                return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body(Map.of(
                        "status", "PAYMENT_FAILED",
                        "bookingStatus", "PAYMENT_FAILED",
                        "balance", wallet.getBalance(),
                        "message", "Insufficient wallet balance."));
            }

            wallet.debit(amount);
            walletRepo.save(wallet);
            WalletTransaction payment = walletTransactionRepo.save(new WalletTransaction(
                    wallet,
                    "CHARGING_PAYMENT",
                    amount,
                    "SUCCESS",
                    "EV charging payment for " + station.getName(),
                    idempotencyKey));
            Booking booking = bookingRepo.save(new Booking(
                    user, station, date, slot, vehicle.trim(), "CONFIRMED",
                    chargingUnits, amount, "SUCCESS", payment.getId()));
            station.setAvailableChargers(station.getAvailableChargers() - 1);
            stationRepo.save(station);
            return ResponseEntity.status(HttpStatus.CREATED).body(toPaidResponse(booking));
        } catch (NumberFormatException | DateTimeParseException exception) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Enter a valid station ID and date."));
        }
    }

    @GetMapping("/my")
    public ResponseEntity<?> getMyBookings(Authentication authentication) {
        User user = userRepo.findByEmailIgnoreCase(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Please sign in to view your bookings."));
        }
        return ResponseEntity.ok(bookingRepo.findByUserIdOrderByBookingDateDesc(user.getId())
                .stream().map(this::toResponse).toList());
    }

    @PutMapping("/{id}/cancel")
    @Transactional
    public ResponseEntity<?> cancelBooking(
            @PathVariable Long id,
            Authentication authentication) {
        User user = userRepo.findByEmailIgnoreCase(authentication.getName()).orElse(null);
        Booking booking = bookingRepo.findByIdForUpdate(id).orElse(null);
        if (user == null || booking == null) {
            return ResponseEntity.notFound().build();
        }
        if (!booking.getUser().getId().equals(user.getId())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "You can only cancel your own bookings."));
        }
        if (!"CONFIRMED".equals(booking.getStatus())) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "This booking can no longer be cancelled."));
        }
        if (booking.getBookingDate().isBefore(LocalDate.now())
                || (booking.getBookingDate().equals(LocalDate.now())
                && slotTime(booking.getSlot()).isBefore(LocalTime.now()))) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Only upcoming bookings can be cancelled."));
        }

        booking.setStatus("CANCELLED");
        Station station = stationRepo.findByIdForUpdate(booking.getStation().getId()).orElseThrow();
        station.setAvailableChargers(station.getAvailableChargers() + 1);
        stationRepo.save(station);
        Booking cancelled = bookingRepo.save(booking);

        BigDecimal refundAmount = BigDecimal.ZERO.setScale(2);
        BigDecimal balance = walletRepo.findByUserId(user.getId())
                .map(Wallet::getBalance).orElse(BigDecimal.ZERO.setScale(2));
        if ("SUCCESS".equals(booking.getPaymentStatus()) && booking.getPaymentTransactionId() != null) {
            WalletTransaction source = walletTransactionRepo
                    .findByIdForUpdate(booking.getPaymentTransactionId()).orElse(null);
            if (source != null
                    && "CHARGING_PAYMENT".equals(source.getType())
                    && "SUCCESS".equals(source.getStatus())
                    && walletRefundRepo.findBySourceTransactionId(source.getId()).isEmpty()) {
                Wallet wallet = walletRepo.findByUserIdForUpdate(user.getId()).orElseThrow();
                refundAmount = booking.getAmountPaid() == null
                        ? BigDecimal.ZERO.setScale(2)
                        : booking.getAmountPaid().setScale(2);
                wallet.credit(refundAmount);
                walletRepo.save(wallet);
                WalletTransaction refundTransaction = walletTransactionRepo.save(new WalletTransaction(
                        wallet,
                        "REFUND",
                        refundAmount,
                        "SUCCESS",
                        "Booking cancellation refund for booking #" + booking.getId(),
                        "booking-cancel-refund-" + booking.getId()));
                walletRefundRepo.save(new WalletRefund(
                        source, refundTransaction, BigDecimal.ZERO.setScale(2), refundAmount));
                balance = wallet.getBalance();
            } else if (source != null) {
                balance = walletRepo.findByUserId(user.getId())
                        .map(Wallet::getBalance).orElse(balance);
            }
        }

        Map<String, Object> response = new java.util.LinkedHashMap<>(toResponse(cancelled));
        response.put("refundAmount", refundAmount);
        response.put("balance", balance);
        response.put("message", refundAmount.compareTo(BigDecimal.ZERO) > 0
                ? "Booking cancelled. ₹" + refundAmount + " refunded to your wallet."
                : "Booking cancelled.");
        return ResponseEntity.ok(response);
    }

    private Map<String, Object> toResponse(Booking booking) {
        Station station = booking.getStation();
        return Map.ofEntries(
                Map.entry("id", booking.getId()),
                Map.entry("stationId", station.getId()),
                Map.entry("stationName", station.getName()),
                Map.entry("city", station.getCity()),
                Map.entry("address", station.getAddress()),
                Map.entry("latitude", station.getLatitude()),
                Map.entry("longitude", station.getLongitude()),
                Map.entry("date", booking.getBookingDate()),
                Map.entry("slot", booking.getSlot()),
                Map.entry("vehicle", booking.getVehicle()),
                Map.entry("status", booking.getStatus()),
                Map.entry("paymentStatus", booking.getPaymentStatus() == null
                        ? "NOT_REQUIRED" : booking.getPaymentStatus()),
                Map.entry("chargingUnits", booking.getChargingUnits() == null
                        ? BigDecimal.ZERO : booking.getChargingUnits()),
                Map.entry("amountPaid", booking.getAmountPaid() == null
                        ? BigDecimal.ZERO : booking.getAmountPaid()),
                Map.entry("paymentTransactionId", booking.getPaymentTransactionId() == null
                        ? 0 : booking.getPaymentTransactionId()));
    }

    private Map<String, Object> toPaidResponse(Booking booking) {
        Map<String, Object> response = new java.util.LinkedHashMap<>(toResponse(booking));
        response.put("status", "CONFIRMED");
        response.put("paymentStatus", "SUCCESS");
        response.put("bookingStatus", booking.getStatus());
        response.put("balance", walletRepo.findByUserId(booking.getUser().getId())
                .map(Wallet::getBalance).orElse(BigDecimal.ZERO));
        response.put("message", "Payment successful. Booking confirmed.");
        return response;
    }

    private String text(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private LocalTime slotTime(String slot) {
        return LocalTime.parse(slot, java.time.format.DateTimeFormatter.ofPattern("h:mm a"));
    }
}
