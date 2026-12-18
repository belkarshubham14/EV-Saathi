package com.evsaathi.backend.evagent;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "mechanics")
public class Mechanic {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String city;
    private String phone;
    private String services;
    private double latitude;
    private double longitude;

    public Mechanic() {
    }

    public Mechanic(String name, String city, String phone, String services,
                    double latitude, double longitude) {
        this.name = name;
        this.city = city;
        this.phone = phone;
        this.services = services;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getCity() { return city; }
    public String getPhone() { return phone; }
    public String getServices() { return services; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
}
