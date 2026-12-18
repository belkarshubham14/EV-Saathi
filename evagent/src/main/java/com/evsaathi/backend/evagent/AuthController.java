package com.evsaathi.backend.evagent;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepo userRepo;
    private final WalletRepo walletRepo;
    private final StationRepo stationRepo;
    private final StationOperatorRepo stationOperatorRepo;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String adminEmail;
    private final String adminPassword;

    public AuthController(
            UserRepo userRepo,
            WalletRepo walletRepo,
            StationRepo stationRepo,
            StationOperatorRepo stationOperatorRepo,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            @Value("${app.admin.email:}") String adminEmail,
            @Value("${app.admin.password:}") String adminPassword) {
        this.userRepo = userRepo;
        this.walletRepo = walletRepo;
        this.stationRepo = stationRepo;
        this.stationOperatorRepo = stationOperatorRepo;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.adminEmail = adminEmail.trim().toLowerCase();
        this.adminPassword = adminPassword;
    }

    @PostMapping("/signup")
    @Transactional
    public ResponseEntity<?> signup(@RequestBody Map<String, String> data) {
        String name = trim(data.get("name"));
        String email = trim(data.get("email")).toLowerCase();
        String phone = trim(data.get("phone"));
        String password = data.get("password");

        if (name.isBlank() || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
                || !phone.matches("^\\+?[0-9() -]{8,20}$")
                || password == null || password.length() < 8 || password.length() > 72) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "Enter a valid name, email, phone, and a password between 8 and 72 characters."));
        }
        if (userRepo.existsByEmailIgnoreCase(email)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("message", "An account with this email already exists."));
        }

        User user = userRepo.save(new User(
                name, email, phone, passwordEncoder.encode(password)));
        walletRepo.save(new Wallet(user));
        return ResponseEntity.status(HttpStatus.CREATED).body(authResponse(user));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> data) {
        String email = trim(data.get("email")).toLowerCase();
        String password = data.get("password");
        User user = userRepo.findByEmailIgnoreCase(email).orElse(null);

        if (user == null || password == null
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Invalid email or password."));
        }

        return ResponseEntity.ok(authResponse(user));
    }

    @PostMapping("/station-signup")
    public ResponseEntity<?> stationSignup(@RequestBody Map<String, String> data) {
        String name = trim(data.get("name"));
        String email = trim(data.get("email")).toLowerCase();
        String phone = trim(data.get("phone"));
        String password = data.get("password");
        String stationIdText = trim(data.get("stationId"));
        if (name.isBlank() || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
                || !phone.matches("^\\+?[0-9() -]{8,20}$")
                || password == null || password.length() < 8 || password.length() > 72
                || stationIdText.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "Enter your name, a valid email and phone, a password between 8 and 72 characters, and a station."));
        }
        if (stationOperatorRepo.existsByEmailIgnoreCase(email)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("message", "A station account with this email already exists."));
        }

        Long stationId;
        try {
            stationId = Long.parseLong(stationIdText);
        } catch (NumberFormatException exception) {
            return ResponseEntity.badRequest().body(Map.of("message", "Choose a valid station."));
        }
        Station station = stationRepo.findById(stationId).orElse(null);
        if (station == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Choose an existing station."));
        }
        if (stationOperatorRepo.existsByStationId(stationId)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("message", "This station already has an account or a pending owner request."));
        }

        StationOperator operator = stationOperatorRepo.save(new StationOperator(
                name, email, phone, passwordEncoder.encode(password), station));
        return ResponseEntity.accepted().body(Map.of(
                "applicationId", operator.getId(),
                "message", "Your station access request was sent. The admin must approve it before you can view bookings or edit station information.",
                "status", StationOperator.PENDING));
    }

    @PostMapping("/station-login")
    public ResponseEntity<?> stationLogin(@RequestBody Map<String, String> data) {
        String email = trim(data.get("email")).toLowerCase();
        String password = data.get("password");
        StationOperator operator = stationOperatorRepo.findByEmailIgnoreCase(email).orElse(null);
        if (operator == null || password == null
                || !passwordEncoder.matches(password, operator.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Invalid station email or password."));
        }
        if (!StationOperator.APPROVED.equals(operator.getStatus())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Your station request is waiting for admin approval."));
        }

        return ResponseEntity.ok(Map.of(
                "message", "Station authentication successful.",
                "token", jwtService.createStationToken(operator.getEmail()),
                "operator", Map.of(
                        "name", operator.getName(),
                        "email", operator.getEmail(),
                        "stationId", operator.getStation().getId(),
                        "stationName", operator.getStation().getName())));
    }

    @PostMapping("/admin-login")
    public ResponseEntity<?> adminLogin(@RequestBody Map<String, String> data) {
        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "message", "Admin login is not configured. Set EVSAATHI_ADMIN_EMAIL and EVSAATHI_ADMIN_PASSWORD, then restart the backend."));
        }

        String email = trim(data.get("email")).toLowerCase();
        String password = data.get("password");
        boolean emailMatches = MessageDigest.isEqual(
                adminEmail.getBytes(StandardCharsets.UTF_8),
                email.getBytes(StandardCharsets.UTF_8));
        boolean passwordMatches = password != null && MessageDigest.isEqual(
                adminPassword.getBytes(StandardCharsets.UTF_8),
                password.getBytes(StandardCharsets.UTF_8));
        if (!emailMatches || !passwordMatches) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Invalid admin email or password."));
        }

        return ResponseEntity.ok(Map.of(
                "message", "Admin authentication successful.",
                "token", jwtService.createAdminToken(adminEmail),
                "admin", Map.of("email", adminEmail)));
    }

    private Map<String, Object> authResponse(User user) {
        return Map.of(
                "message", "Authentication successful.",
                "token", jwtService.createToken(user.getEmail()),
                "user", Map.of(
                        "id", user.getId(),
                        "name", user.getName(),
                        "email", user.getEmail(),
                        "phone", user.getPhone()));
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
