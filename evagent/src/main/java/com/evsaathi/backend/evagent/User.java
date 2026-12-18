package com.evsaathi.backend.evagent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Column(unique = true, nullable = false)
    private String email;

    @Column(nullable = false)
    private String phone;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean phoneVerified;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean smsNotificationsEnabled;

    private Instant phoneOtpSentAt;

    @Column(nullable = false, columnDefinition = "integer default 0")
    private int phoneOtpAttempts;

    public User() {
    }

    public User(String name, String email, String phone, String passwordHash) {
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.passwordHash = passwordHash;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getPasswordHash() { return passwordHash; }
    public boolean isPhoneVerified() { return phoneVerified; }
    public void setPhoneVerified(boolean phoneVerified) { this.phoneVerified = phoneVerified; }
    public boolean isSmsNotificationsEnabled() { return smsNotificationsEnabled; }
    public void setSmsNotificationsEnabled(boolean smsNotificationsEnabled) {
        this.smsNotificationsEnabled = smsNotificationsEnabled;
    }
    public Instant getPhoneOtpSentAt() { return phoneOtpSentAt; }
    public void setPhoneOtpSentAt(Instant phoneOtpSentAt) { this.phoneOtpSentAt = phoneOtpSentAt; }
    public int getPhoneOtpAttempts() { return phoneOtpAttempts; }
    public void setPhoneOtpAttempts(int phoneOtpAttempts) { this.phoneOtpAttempts = phoneOtpAttempts; }
}
