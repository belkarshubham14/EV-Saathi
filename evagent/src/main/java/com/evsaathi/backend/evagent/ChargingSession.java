package com.evsaathi.backend.evagent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "charging_sessions")
public class ChargingSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "booking_id", nullable = false, unique = true)
    private Booking booking;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal selectedUnits;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal unitsConsumed = BigDecimal.ZERO.setScale(2);

    private Instant startedAt;
    private Instant stoppedAt;

    @Column(nullable = false)
    private boolean simulated;

    protected ChargingSession() {}

    public ChargingSession(Booking booking) {
        this.booking = booking;
        this.status = "AUTHORIZED";
        this.selectedUnits = booking.getChargingUnits() == null
                ? BigDecimal.ZERO.setScale(2) : booking.getChargingUnits().setScale(2);
        this.simulated = true;
    }

    public Long getId() { return id; }
    public Booking getBooking() { return booking; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getSelectedUnits() { return selectedUnits; }
    public BigDecimal getUnitsConsumed() { return unitsConsumed; }
    public void setUnitsConsumed(BigDecimal unitsConsumed) { this.unitsConsumed = unitsConsumed; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getStoppedAt() { return stoppedAt; }
    public void setStoppedAt(Instant stoppedAt) { this.stoppedAt = stoppedAt; }
    public boolean isSimulated() { return simulated; }
}
