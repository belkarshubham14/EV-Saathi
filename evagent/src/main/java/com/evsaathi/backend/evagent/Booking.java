package com.evsaathi.backend.evagent;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "station_id", nullable = false)
    private Station station;

    private LocalDate bookingDate;
    private String slot;
    private String vehicle;
    private String status;
    private BigDecimal chargingUnits;
    private BigDecimal amountPaid;
    private String paymentStatus;
    private Long paymentTransactionId;

    public Booking() {
    }

    public Booking(User user, Station station, LocalDate bookingDate,
                   String slot, String vehicle, String status) {
        this.user = user;
        this.station = station;
        this.bookingDate = bookingDate;
        this.slot = slot;
        this.vehicle = vehicle;
        this.status = status;
    }

    public Booking(User user, Station station, LocalDate bookingDate,
                   String slot, String vehicle, String status,
                   BigDecimal chargingUnits, BigDecimal amountPaid,
                   String paymentStatus, Long paymentTransactionId) {
        this(user, station, bookingDate, slot, vehicle, status);
        this.chargingUnits = chargingUnits;
        this.amountPaid = amountPaid;
        this.paymentStatus = paymentStatus;
        this.paymentTransactionId = paymentTransactionId;
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public Station getStation() { return station; }
    public LocalDate getBookingDate() { return bookingDate; }
    public String getSlot() { return slot; }
    public String getVehicle() { return vehicle; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getChargingUnits() { return chargingUnits; }
    public BigDecimal getAmountPaid() { return amountPaid; }
    public String getPaymentStatus() { return paymentStatus; }
    public Long getPaymentTransactionId() { return paymentTransactionId; }
}
