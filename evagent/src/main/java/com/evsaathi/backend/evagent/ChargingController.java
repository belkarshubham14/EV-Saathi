package com.evsaathi.backend.evagent;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ChargingController {
    private static final Duration OTP_LIFETIME = Duration.ofMinutes(2);
    private static final Duration OTP_RESEND_COOLDOWN = Duration.ofSeconds(60);
    private static final int MAX_ATTEMPTS = 5;

    private final UserRepo userRepo;
    private final StationRepo stationRepo;
    private final BookingRepo bookingRepo;
    private final OtpVerificationRepo otpRepo;
    private final ChargingSessionRepo sessionRepo;
    private final WalletRepo walletRepo;
    private final WalletTransactionRepo walletTransactionRepo;
    private final SecureRandom random = new SecureRandom();

    public ChargingController(
            UserRepo userRepo,
            StationRepo stationRepo,
            BookingRepo bookingRepo,
            OtpVerificationRepo otpRepo,
            ChargingSessionRepo sessionRepo,
            WalletRepo walletRepo,
            WalletTransactionRepo walletTransactionRepo) {
        this.userRepo = userRepo;
        this.stationRepo = stationRepo;
        this.bookingRepo = bookingRepo;
        this.otpRepo = otpRepo;
        this.sessionRepo = sessionRepo;
        this.walletRepo = walletRepo;
        this.walletTransactionRepo = walletTransactionRepo;
    }

    @PostMapping({"/stations/verify", "/stations/verify-qr"})
    @Transactional
    public ResponseEntity<?> verifyStation(
            @RequestBody Map<String, Object> data,
            Authentication authentication) {
        String code = text(data.get("stationCode"));
        String bookingText = text(data.get("bookingId"));
        if (code == null || bookingText == null) {
            return badRequest("Station ID and booking ID are required.");
        }
        Long bookingId;
        try {
            bookingId = Long.parseLong(bookingText);
        } catch (NumberFormatException exception) {
            return badRequest("Enter a valid booking ID.");
        }

        User user = authenticatedUser(authentication);
        Booking booking = bookingRepo.findByIdForUpdate(bookingId).orElse(null);
        if (booking == null) {
            return notFound("Booking not found.");
        }
        if (!booking.getUser().getId().equals(user.getId())) {
            return forbidden("This booking does not belong to your account.");
        }
        Station station = stationRepo.findByStationCodeIgnoreCase(code).orElse(null);
        if (station == null) {
            return notFound("Station ID is invalid.");
        }
        if (!booking.getStation().getId().equals(station.getId())) {
            return badRequest("The station ID does not match your confirmed booking.");
        }
        if (!"CONFIRMED".equals(booking.getStatus())
                || !"SUCCESS".equals(booking.getPaymentStatus())
                || booking.getChargingUnits() == null) {
            return conflict("A wallet-paid confirmed booking is required.");
        }
        if (station.getAvailableChargers() <= 0) {
            return conflict("This station currently has no available chargers.");
        }
        if (sessionRepo.findByBookingId(bookingId).isPresent()) {
            return conflict("This booking has already been used for charging.");
        }
        if (booking.getBookingDate().isBefore(LocalDate.now())) {
            return badRequest("This booking date has passed.");
        }

        return ResponseEntity.ok(Map.of(
                "verified", true,
                "bookingId", booking.getId(),
                "stationId", station.getId(),
                "stationCode", station.getStationCode(),
                "stationName", station.getName(),
                "chargingUnits", booking.getChargingUnits(),
                "chargingRate", BigDecimal.valueOf(station.getPricePerKwh()).setScale(2),
                "message", "Station verified. Generate a charging OTP."));
    }

    @PostMapping("/charging/otp/generate")
    @Transactional
    public ResponseEntity<?> generateOtp(
            @RequestBody Map<String, Object> data,
            Authentication authentication) {
        Long bookingId = requiredId(data, "bookingId");
        if (bookingId == null) return badRequest("Booking ID is required.");
        User user = authenticatedUser(authentication);
        Booking booking = bookingRepo.findByIdForUpdate(bookingId).orElse(null);
        if (booking == null) return notFound("Booking not found.");
        if (!booking.getUser().getId().equals(user.getId())) return forbidden("Booking ownership mismatch.");
        if (!"CONFIRMED".equals(booking.getStatus()) || !"SUCCESS".equals(booking.getPaymentStatus())) {
            return conflict("A wallet-paid confirmed booking is required.");
        }

        OtpVerification existing = otpRepo.findTopByBookingIdOrderByCreatedAtDesc(bookingId).orElse(null);
        if (existing != null && !existing.isUsed()
                && Duration.between(existing.getCreatedAt(), Instant.now()).compareTo(OTP_RESEND_COOLDOWN) < 0) {
            long seconds = OTP_RESEND_COOLDOWN.minus(
                    Duration.between(existing.getCreatedAt(), Instant.now())).toSeconds() + 1;
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of(
                    "message", "Please wait before requesting another OTP.",
                    "retryAfterSeconds", Math.max(1, seconds)));
        }

        String otp = String.valueOf(100000 + random.nextInt(900000));
        OtpVerification verification = new OtpVerification(
                booking, sha256(otp), Instant.now().plus(OTP_LIFETIME));
        otpRepo.save(verification);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("bookingId", booking.getId());
        response.put("stationCode", booking.getStation().getStationCode());
        response.put("stationName", booking.getStation().getName());
        response.put("otp", otp);
        response.put("expiresInSeconds", OTP_LIFETIME.toSeconds());
        response.put("resendAfterSeconds", OTP_RESEND_COOLDOWN.toSeconds());
        response.put("message", "Enter this OTP on the selected charging station display.");
        return ResponseEntity.ok(response);
    }

    @PostMapping("/charging/otp/verify")
    @Transactional
    public ResponseEntity<?> verifyOtp(
            @RequestBody Map<String, Object> data,
            Authentication authentication) {
        Long bookingId = requiredId(data, "bookingId");
        String stationCode = text(data.get("stationCode"));
        String otp = text(data.get("otp"));
        if (bookingId == null || stationCode == null || otp == null || !otp.matches("\\d{6}")) {
            return badRequest("Booking ID, station ID, and a 6-digit OTP are required.");
        }
        User user = authenticatedUser(authentication);
        Booking booking = bookingRepo.findByIdForUpdate(bookingId).orElse(null);
        if (booking == null) return notFound("Booking not found.");
        if (!booking.getUser().getId().equals(user.getId())) return forbidden("Booking ownership mismatch.");
        if (!booking.getStation().getStationCode().equalsIgnoreCase(stationCode)) {
            return forbidden("OTP station does not match this booking.");
        }

        OtpVerification verification = otpRepo.findActiveByBookingIdForUpdate(bookingId).orElse(null);
        if (verification == null) return conflict("No active OTP exists for this booking.");
        if (Instant.now().isAfter(verification.getExpiresAt())) {
            return status(HttpStatus.GONE, "OTP expired. Generate a new OTP.");
        }
        if (verification.getAttempts() >= MAX_ATTEMPTS) {
            return status(HttpStatus.TOO_MANY_REQUESTS, "Too many incorrect OTP attempts.");
        }
        if (!sha256(otp).equals(verification.getOtpHash())) {
            verification.incrementAttempts();
            otpRepo.save(verification);
            return status(HttpStatus.UNAUTHORIZED, "Invalid OTP.");
        }

        verification.setUsed(true);
        otpRepo.save(verification);
        if (sessionRepo.findByBookingId(bookingId).isPresent()) {
            return conflict("This booking already has a charging session.");
        }
        ChargingSession session = sessionRepo.save(new ChargingSession(booking));
        booking.setStatus("IN_PROGRESS");
        bookingRepo.save(booking);
        return ResponseEntity.ok(Map.of(
                "authorized", true,
                "sessionId", session.getId(),
                "bookingId", bookingId,
                "stationCode", stationCode,
                "status", "AUTHORIZED",
                "message", "OTP verified. Charger authorization granted."));
    }

    @PostMapping("/charging/start")
    @Transactional
    public ResponseEntity<?> startSession(
            @RequestBody Map<String, Object> data,
            Authentication authentication) {
        Long sessionId = requiredId(data, "sessionId");
        if (sessionId == null) return badRequest("Charging session ID is required.");
        ChargingSession session = sessionRepo.findByIdForUpdate(sessionId).orElse(null);
        if (session == null) return notFound("Charging session not found.");
        User user = authenticatedUser(authentication);
        if (!session.getBooking().getUser().getId().equals(user.getId())) return forbidden("Session ownership mismatch.");
        if (!"AUTHORIZED".equals(session.getStatus())) {
            return conflict("Charging session is not authorized or has already started.");
        }
        session.setStatus("CHARGING");
        session.setStartedAt(Instant.now());
        sessionRepo.save(session);
        return ResponseEntity.ok(sessionResponse(session));
    }

    @PostMapping("/charging/stop")
    @Transactional
    public ResponseEntity<?> stopSession(
            @RequestBody Map<String, Object> data,
            Authentication authentication) {
        Long sessionId = requiredId(data, "sessionId");
        if (sessionId == null) return badRequest("Charging session ID is required.");
        ChargingSession session = sessionRepo.findByIdForUpdate(sessionId).orElse(null);
        if (session == null) return notFound("Charging session not found.");
        User user = authenticatedUser(authentication);
        if (!session.getBooking().getUser().getId().equals(user.getId())) return forbidden("Session ownership mismatch.");
        if (!"CHARGING".equals(session.getStatus())) {
            return conflict("Charging session is not currently running.");
        }

        String unitsText = text(data.get("unitsConsumed"));
        BigDecimal consumed;
        if (unitsText == null) {
            consumed = session.getSelectedUnits().multiply(new BigDecimal("0.80"))
                    .setScale(2, RoundingMode.HALF_UP);
        } else {
            try {
                consumed = new BigDecimal(unitsText).setScale(2, RoundingMode.HALF_UP);
            } catch (NumberFormatException exception) {
                return badRequest("Enter a valid consumed-units value.");
            }
        }
        if (consumed.compareTo(BigDecimal.ZERO) < 0
                || consumed.compareTo(session.getSelectedUnits()) > 0) {
            return badRequest("Consumed units cannot exceed selected units.");
        }
        session.setUnitsConsumed(consumed);
        session.setStatus("COMPLETED");
        session.setStoppedAt(Instant.now());
        sessionRepo.save(session);

        Booking booking = session.getBooking();
        BigDecimal paid = booking.getAmountPaid();
        BigDecimal actual = consumed.multiply(
                        BigDecimal.valueOf(booking.getStation().getPricePerKwh()))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal refund = paid.subtract(actual).max(BigDecimal.ZERO);
        if (refund.compareTo(BigDecimal.ZERO) > 0) {
            Wallet wallet = walletRepo.findByUserIdForUpdate(user.getId())
                    .orElseThrow();
            wallet.credit(refund);
            walletRepo.save(wallet);
            walletTransactionRepo.save(new WalletTransaction(
                    wallet, "REFUND", refund, "SUCCESS",
                    "Automatic refund for charging session #" + session.getId(),
                    "charging-refund-" + session.getId()));
        }
        booking.setStatus("COMPLETED");
        bookingRepo.save(booking);

        Map<String, Object> response = new LinkedHashMap<>(sessionResponse(session));
        response.put("actualAmount", actual);
        response.put("refundAmount", refund);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/charging/session/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getSession(
            @PathVariable Long id,
            Authentication authentication) {
        ChargingSession session = sessionRepo.findById(id).orElse(null);
        if (session == null) return notFound("Charging session not found.");
        if (!session.getBooking().getUser().getId().equals(
                authenticatedUser(authentication).getId())) {
            return forbidden("Session ownership mismatch.");
        }
        return ResponseEntity.ok(sessionResponse(session));
    }

    private Map<String, Object> sessionResponse(ChargingSession session) {
        Booking booking = session.getBooking();
        Station station = booking.getStation();
        BigDecimal remaining = session.getSelectedUnits().subtract(session.getUnitsConsumed())
                .max(BigDecimal.ZERO);
        BigDecimal estimated = session.getUnitsConsumed().multiply(
                        BigDecimal.valueOf(station.getPricePerKwh()))
                .setScale(2, RoundingMode.HALF_UP);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("sessionId", session.getId());
        response.put("bookingId", booking.getId());
        response.put("stationName", station.getName());
        response.put("stationCode", station.getStationCode());
        response.put("status", session.getStatus());
        response.put("selectedUnits", session.getSelectedUnits());
        response.put("unitsConsumed", session.getUnitsConsumed());
        response.put("remainingUnits", remaining);
        response.put("chargingRate", BigDecimal.valueOf(station.getPricePerKwh()).setScale(2));
        response.put("estimatedAmount", estimated);
        response.put("startedAt", session.getStartedAt());
        response.put("stoppedAt", session.getStoppedAt());
        response.put("simulated", session.isSimulated());
        return response;
    }

    private User authenticatedUser(Authentication authentication) {
        if (authentication == null) throw new org.springframework.web.server.ResponseStatusException(
                HttpStatus.UNAUTHORIZED, "Authentication required.");
        return userRepo.findByEmailIgnoreCase(authentication.getName())
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Customer account was not found."));
    }

    private Long requiredId(Map<String, Object> data, String key) {
        if (data == null) return null;
        try {
            return Long.parseLong(text(data.get(key)));
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private String text(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }
    private ResponseEntity<?> badRequest(String message) {
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }
    private ResponseEntity<?> conflict(String message) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", message));
    }
    private ResponseEntity<?> forbidden(String message) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", message));
    }
    private ResponseEntity<?> notFound(String message) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", message));
    }
    private ResponseEntity<?> status(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
