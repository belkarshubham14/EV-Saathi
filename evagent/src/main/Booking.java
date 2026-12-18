package com.evsaathi.backend.evagent;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String customerName;
    private Long stationId;
    private String stationName;
    private LocalDate bookingDate;
    private LocalTime bookingTime;
    private String status;

    public Booking() {
    }

    public Booking(String customerName, Long stationId,
                   String stationName, LocalDate bookingDate,
                   LocalTime bookingTime, String status) {

        this.customerName = customerName;
        this.stationId = stationId;
        this.stationName = stationName;
        this.bookingDate = bookingDate;
        this.bookingTime = bookingTime;
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public String getCustomerName() {
        return customerName;
    }

    public Long getStationId() {
        return stationId;
    }

    public String getStationName() {
        return stationName;
    }

    public LocalDate getBookingDate() {
        return bookingDate;
    }

    public LocalTime getBookingTime() {
        return bookingTime;
    }

    public String getStatus() {
        return status;
    }
}
