package com.evsaathi.backend.evagent;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Column;

@Entity
@Table(name = "stations")
public class Station {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String city;
    private String address;
    private String contactPhone;
    private String chargerType;
    private double pricePerKwh;
    private double latitude;
    private double longitude;
    private String openingHours;
    private int waitingTime;
    private int availableChargers;
    private String paymentMethods;
    @Column(unique = true)
    private String stationCode;

    public Station() {
    }

    public Station(String name, String city, String address, String chargerType,
                   double pricePerKwh, double latitude, double longitude,
                   String openingHours, int waitingTime, int availableChargers,
                   String paymentMethods) {
        this.name = name;
        this.city = city;
        this.address = address;
        this.chargerType = chargerType;
        this.pricePerKwh = pricePerKwh;
        this.latitude = latitude;
        this.longitude = longitude;
        this.openingHours = openingHours;
        this.waitingTime = waitingTime;
        this.availableChargers = availableChargers;
        this.paymentMethods = paymentMethods;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getCity() { return city; }
    public String getAddress() { return address; }
    public String getContactPhone() { return contactPhone; }
    public String getChargerType() { return chargerType; }
    public double getPricePerKwh() { return pricePerKwh; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public String getOpeningHours() { return openingHours; }
    public int getWaitingTime() { return waitingTime; }
    public int getAvailableChargers() { return availableChargers; }
    public String getPaymentMethods() { return paymentMethods; }
    public String getStationCode() { return stationCode; }
    public void setStationCode(String stationCode) { this.stationCode = stationCode; }

    public void setAvailableChargers(int availableChargers) {
        this.availableChargers = availableChargers;
    }

    public void updatePartnerDetails(
            String name,
            String address,
            String contactPhone,
            String chargerType,
            double pricePerKwh,
            String openingHours,
            int availableChargers) {
        this.name = name;
        this.address = address;
        this.contactPhone = contactPhone;
        this.chargerType = chargerType;
        this.pricePerKwh = pricePerKwh;
        this.openingHours = openingHours;
        this.availableChargers = availableChargers;
    }

    // Keep the original API property names available for existing clients.
    public String getLocation() { return city; }
    public String getCharger() { return chargerType; }
    public double getPrice() { return pricePerKwh; }
}
