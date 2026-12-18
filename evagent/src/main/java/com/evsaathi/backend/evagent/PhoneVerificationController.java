package com.evsaathi.backend.evagent;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/phone-verification")
public class PhoneVerificationController {

    private static final Duration OTP_LIFETIME = Duration.ofMinutes(5);
    private static final Duration SEND_COOLDOWN = Duration.ofSeconds(60);
    private static final int MAX_VERIFY_ATTEMPTS = 5;

    private final UserRepo userRepo;
    private final Msg91OtpClient msg91OtpClient;

    public PhoneVerificationController(UserRepo userRepo, Msg91OtpClient msg91OtpClient) {
        this.userRepo = userRepo;
        this.msg91OtpClient = msg91OtpClient;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> getStatus(Authentication authentication) {
        Optional<User> user = userRepo.findByEmailIgnoreCase(authentication.getName());
        if (user.isEmpty()) {
            return response(HttpStatus.UNAUTHORIZED, "Customer account was not found.");
        }
        User account = user.get();
        return ResponseEntity.ok(Map.of(
                "phoneMasked", maskPhone(account.getPhone()),
                "phoneVerified", account.isPhoneVerified(),
                "smsNotificationsEnabled", account.isSmsNotificationsEnabled(),
                "otpConfigured", msg91OtpClient.isConfigured()));
    }

    @PutMapping("/preferences")
    @Transactional
    public ResponseEntity<Map<String, Object>> updatePreferences(
            Authentication authentication,
            @RequestBody PreferencesRequest request) {
        if (request == null || request.smsNotificationsEnabled() == null) {
            return response(HttpStatus.BAD_REQUEST, "Choose whether to receive OTP SMS notifications.");
        }
        Optional<User> user = userRepo.findByEmailIgnoreCaseForUpdate(authentication.getName());
        if (user.isEmpty()) {
            return response(HttpStatus.UNAUTHORIZED, "Customer account was not found.");
        }
        User account = user.get();
        account.setSmsNotificationsEnabled(request.smsNotificationsEnabled());
        userRepo.save(account);
        return ResponseEntity.ok(Map.of(
                "smsNotificationsEnabled", account.isSmsNotificationsEnabled(),
                "phoneVerified", account.isPhoneVerified(),
                "message", account.isSmsNotificationsEnabled()
                        ? "SMS notifications enabled for your registered mobile."
                        : "SMS notifications disabled."));
    }

    @PostMapping("/send")
    @Transactional
    public ResponseEntity<Map<String, Object>> sendOtp(Authentication authentication) {
        Optional<User> user = userRepo.findByEmailIgnoreCaseForUpdate(authentication.getName());
        if (user.isEmpty()) {
            return response(HttpStatus.UNAUTHORIZED, "Customer account was not found.");
        }
        User account = user.get();
        if (!account.isSmsNotificationsEnabled()) {
            return response(HttpStatus.FORBIDDEN, "Enable SMS notifications before requesting an OTP.");
        }
        if (account.isPhoneVerified()) {
            return response(HttpStatus.CONFLICT, "This mobile number is already verified.");
        }
        if (!msg91OtpClient.isConfigured()) {
            return response(HttpStatus.SERVICE_UNAVAILABLE,
                    "SMS OTP is not configured. Set the MSG91 server environment variables first.");
        }
        String phone = normalizeIndianMobile(account.getPhone());
        if (phone == null) {
            return response(HttpStatus.BAD_REQUEST,
                    "Add a valid Indian mobile number to your account before requesting an OTP.");
        }
        Instant now = Instant.now();
        Instant lastSentAt = account.getPhoneOtpSentAt();
        if (lastSentAt != null && Duration.between(lastSentAt, now).compareTo(SEND_COOLDOWN) < 0) {
            long remainingSeconds = SEND_COOLDOWN.minus(Duration.between(lastSentAt, now)).toSeconds() + 1;
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of(
                    "message", "Please wait before requesting another OTP.",
                    "retryAfterSeconds", remainingSeconds));
        }

        msg91OtpClient.sendOtp(phone);
        account.setPhoneOtpSentAt(now);
        account.setPhoneOtpAttempts(0);
        userRepo.save(account);
        return ResponseEntity.ok(Map.of(
                "message", "OTP sent to your registered mobile number.",
                "phoneMasked", maskPhone(account.getPhone()),
                "expiresInSeconds", OTP_LIFETIME.toSeconds(),
                "resendAfterSeconds", SEND_COOLDOWN.toSeconds()));
    }

    @PostMapping("/verify")
    @Transactional
    public ResponseEntity<Map<String, Object>> verifyOtp(
            Authentication authentication,
            @RequestBody VerifyOtpRequest request) {
        if (request == null || request.otp() == null || !request.otp().matches("\\d{6}")) {
            return response(HttpStatus.BAD_REQUEST, "Enter the 6-digit OTP sent to your mobile.");
        }
        Optional<User> user = userRepo.findByEmailIgnoreCaseForUpdate(authentication.getName());
        if (user.isEmpty()) {
            return response(HttpStatus.UNAUTHORIZED, "Customer account was not found.");
        }
        User account = user.get();
        if (!account.isSmsNotificationsEnabled()) {
            return response(HttpStatus.FORBIDDEN, "Enable SMS notifications before verifying your phone.");
        }
        Instant sentAt = account.getPhoneOtpSentAt();
        if (sentAt == null || Duration.between(sentAt, Instant.now()).compareTo(OTP_LIFETIME) > 0) {
            return response(HttpStatus.GONE, "OTP expired. Request a new code.");
        }
        if (account.getPhoneOtpAttempts() >= MAX_VERIFY_ATTEMPTS) {
            return response(HttpStatus.TOO_MANY_REQUESTS, "Too many incorrect attempts. Request a new OTP.");
        }

        account.setPhoneOtpAttempts(account.getPhoneOtpAttempts() + 1);
        String phone = normalizeIndianMobile(account.getPhone());
        if (phone == null) {
            userRepo.save(account);
            return response(HttpStatus.BAD_REQUEST, "Your account mobile number is invalid.");
        }
        if (!msg91OtpClient.verifyOtp(phone, request.otp())) {
            userRepo.save(account);
            return response(HttpStatus.BAD_REQUEST, "OTP was not accepted. Check the code and try again.");
        }

        account.setPhoneVerified(true);
        account.setPhoneOtpAttempts(0);
        userRepo.save(account);
        return ResponseEntity.ok(Map.of(
                "phoneVerified", true,
                "message", "Mobile number verified successfully."));
    }

    private ResponseEntity<Map<String, Object>> response(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }

    private String normalizeIndianMobile(String value) {
        String digits = value == null ? "" : value.replaceAll("\\D", "");
        if (digits.startsWith("0") && digits.length() == 11) {
            digits = digits.substring(1);
        }
        if (digits.matches("[6-9]\\d{9}")) {
            return "91" + digits;
        }
        return digits.matches("91[6-9]\\d{9}") ? digits : null;
    }

    private String maskPhone(String value) {
        String digits = value == null ? "" : value.replaceAll("\\D", "");
        if (digits.length() < 4) {
            return "Mobile number on file";
        }
        return "******" + digits.substring(digits.length() - 4);
    }

    public record PreferencesRequest(Boolean smsNotificationsEnabled) {
    }

    public record VerifyOtpRequest(String otp) {
    }
}
