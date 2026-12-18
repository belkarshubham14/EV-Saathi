package com.evsaathi.backend.evagent;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Component
public class Msg91OtpClient {

    private static final String API_ROOT = "https://control.msg91.com/api/v5/otp";
    private final String authKey;
    private final String templateId;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public Msg91OtpClient(
            @Value("${app.msg91.auth-key:}") String authKey,
            @Value("${app.msg91.template-id:}") String templateId,
            ObjectMapper objectMapper) {
        this.authKey = authKey.trim();
        this.templateId = templateId.trim();
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public boolean isConfigured() {
        return !authKey.isBlank() && !templateId.isBlank();
    }

    public void sendOtp(String phone) {
        String query = "?template_id=" + encode(templateId)
                + "&mobile=" + encode(phone)
                + "&authkey=" + encode(authKey)
                + "&otp_length=6&otp_expiry=5";
        JsonNode response = sendRequest("POST", query, "{}");
        if (!"success".equalsIgnoreCase(response.path("type").asText())) {
            throw providerUnavailable();
        }
    }

    public boolean verifyOtp(String phone, String otp) {
        String query = "/verify?otp=" + encode(otp)
                + "&mobile=" + encode(phone)
                + "&authkey=" + encode(authKey);
        JsonNode response = sendRequest("GET", query, null);
        return "success".equalsIgnoreCase(response.path("type").asText());
    }

    private JsonNode sendRequest(String method, String path, String body) {
        if (!isConfigured()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "SMS OTP is not configured for this server.");
        }
        HttpRequest.Builder request = HttpRequest.newBuilder()
                .uri(URI.create(API_ROOT + path))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json");
        if ("POST".equals(method)) {
            request.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        } else {
            request.GET();
        }
        try {
            HttpResponse<String> response = httpClient.send(
                    request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw providerUnavailable();
            }
            JsonNode result = objectMapper.readTree(response.body());
            if (result == null) {
                throw providerUnavailable();
            }
            return result;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw providerUnavailable();
        } catch (IOException exception) {
            throw providerUnavailable();
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private ResponseStatusException providerUnavailable() {
        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "MSG91 could not process the OTP request.");
    }
}
