package com.evsaathi.backend.evagent;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class JwtService {

    private static final long TOKEN_LIFETIME_SECONDS = 60 * 60 * 24;
    private static final String HEADER = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
    private static final Pattern PAYLOAD_PATTERN = Pattern.compile(
            "\\{\"sub\":\"((?:[^\"\\\\]|\\\\.)*)\",\"role\":\"(USER|ADMIN|STATION)\",\"iat\":(\\d+),\"exp\":(\\d+)\\}");

    private final SecretKey signingKey;

    public JwtService(
            @Value("${app.jwt.secret}") String secret) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalArgumentException("The JWT signing key must contain at least 32 bytes.");
        }
        this.signingKey = new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    public String createToken(String email) {
        return createToken(email, "USER");
    }

    public String createAdminToken(String email) {
        return createToken(email, "ADMIN");
    }

    public String createStationToken(String email) {
        return createToken(email, "STATION");
    }

    private String createToken(String email, String role) {
        long issuedAt = Instant.now().getEpochSecond();
        long expiresAt = issuedAt + TOKEN_LIFETIME_SECONDS;
        String payload = "{\"sub\":\"" + escapeJson(email) + "\",\"role\":\"" + role + "\",\"iat\":" + issuedAt
                + ",\"exp\":" + expiresAt + "}";
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String unsignedToken = HEADER + "." + encodedPayload;
        return unsignedToken + "." + sign(unsignedToken);
    }

    public String getEmailIfValid(String token) {
        TokenClaims claims = getClaimsIfValid(token);
        return claims == null ? null : claims.email();
    }

    public TokenClaims getClaimsIfValid(String token) {
        try {
            String[] parts = token.split("\\.", -1);
            if (parts.length != 3 || !HEADER.equals(parts[0])) {
                return null;
            }

            byte[] expected = Base64.getUrlDecoder().decode(sign(parts[0] + "." + parts[1]));
            byte[] actual = Base64.getUrlDecoder().decode(parts[2]);
            if (!java.security.MessageDigest.isEqual(expected, actual)) {
                return null;
            }

            String json = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            Matcher payload = PAYLOAD_PATTERN.matcher(json);
            if (!payload.matches()) {
                return null;
            }
            String subject = unescapeJson(payload.group(1));
            String role = payload.group(2);
            long expiresAt = Long.parseLong(payload.group(4));
            if (subject.isBlank() || expiresAt <= Instant.now().getEpochSecond()) {
                return null;
            }
            return new TokenClaims(subject, role);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    public record TokenClaims(String email, String role) {
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(signingKey);
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not sign the authentication token.", exception);
        }
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private String unescapeJson(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character == '\\' && index + 1 < value.length()) {
                character = value.charAt(++index);
            }
            result.append(character);
        }
        return result.toString();
    }
}
