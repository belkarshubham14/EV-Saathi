package com.evsaathi.backend.evagent;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.HashMap;
import java.util.Map;

@Component
public class DataLoader implements CommandLineRunner {

    private final StationRepo stationRepo;
    private final MechanicRepo mechanicRepo;

    public DataLoader(StationRepo stationRepo, MechanicRepo mechanicRepo) {
        this.stationRepo = stationRepo;
        this.mechanicRepo = mechanicRepo;
    }

    @Override
    public void run(String... args) {
        if (stationRepo.count() == 0) {
            List<Station> stations = List.of(
                    new Station("EV Power Hub", "Pune", "Shivajinagar, Pune, Maharashtra",
                            "Fast Charging", 15.0, 18.5308, 73.8475, "Open 24 hours",
                            10, 4, "UPI, Cash, Card"),
                    new Station("Green Charge Point", "Wagholi", "Nagar Road, Wagholi, Pune",
                            "Normal Charging", 12.0, 18.5793, 73.9780, "7:00 AM - 11:00 PM",
                            20, 3, "UPI, Card"),
                    new Station("Smart EV Station", "Kharadi", "EON Free Zone Road, Kharadi, Pune",
                            "Fast Charging", 18.0, 18.5511, 73.9356, "Open 24 hours",
                            5, 2, "UPI, Cash, Card"),
                    new Station("Mumbai Central EV Hub", "Mumbai", "Mumbai Central, Mumbai, Maharashtra",
                            "Fast Charging", 16.5, 18.9690, 72.8194, "Open 24 hours",
                            8, 6, "UPI, Cash, Card"),
                    new Station("Green Mile Navi Mumbai", "Navi Mumbai", "Vashi, Navi Mumbai, Maharashtra",
                            "Fast Charging", 15.5, 19.0760, 73.0326, "Open 24 hours",
                            12, 5, "UPI, Card"),
                    new Station("Thane Eco Charge", "Thane", "Ghodbunder Road, Thane, Maharashtra",
                            "Normal Charging", 14.0, 19.2183, 72.9781, "6:00 AM - 12:00 AM",
                            15, 3, "UPI, Cash"),
                    new Station("Nashik Green Hub", "Nashik", "Pathardi Phata, Nashik, Maharashtra",
                            "Fast Charging", 14.5, 20.0059, 73.7781, "Open 24 hours",
                            10, 4, "UPI, Cash, Card"),
                    new Station("Nashik Road Charge Point", "Nashik", "Nashik Road, Nashik, Maharashtra",
                            "Normal Charging", 13.0, 19.9512, 73.8432, "7:00 AM - 11:00 PM",
                            18, 3, "UPI, Card"),
                    new Station("Nagpur Metro EV Station", "Nagpur", "Sitabuldi, Nagpur, Maharashtra",
                            "Fast Charging", 15.0, 21.1458, 79.0882, "Open 24 hours",
                            8, 5, "UPI, Cash, Card"),
                    new Station("Nagpur East Charge Hub", "Nagpur", "Wardha Road, Nagpur, Maharashtra",
                            "Normal Charging", 13.5, 21.1004, 79.0651, "6:00 AM - 11:00 PM",
                            14, 3, "UPI, Card"),
                    new Station("Aurangabad EV Point", "Aurangabad", "CIDCO, Aurangabad, Maharashtra",
                            "Fast Charging", 14.5, 19.8771, 75.3537, "Open 24 hours",
                            12, 4, "UPI, Cash, Card"),
                    new Station("Kolhapur Green Charge", "Kolhapur", "Tarabai Park, Kolhapur, Maharashtra",
                            "Normal Charging", 13.0, 16.7050, 74.2433, "7:00 AM - 10:00 PM",
                            16, 3, "UPI, Card")
            );
            stationRepo.saveAll(stations);
        }
        List<Station> stations = stationRepo.findAll();
        Map<String, Integer> codesByPrefix = new HashMap<>();
        for (int index = 0; index < stations.size(); index++) {
            if (stations.get(index).getStationCode() == null
                    || stations.get(index).getStationCode().isBlank()) {
                String prefix = switch (stations.get(index).getCity().toUpperCase()) {
                    case "PUNE" -> "EV-PUNE";
                    case "WAGHOLI" -> "EV-PUNE";
                    case "KHARADI" -> "EV-PUNE";
                    case "MUMBAI", "NAVI MUMBAI" -> "EV-MUM";
                    case "THANE" -> "EV-THE";
                    case "NASHIK" -> "EV-NAS";
                    case "NAGPUR" -> "EV-NGP";
                    case "AURANGABAD" -> "EV-AUR";
                    case "KOLHAPUR" -> "EV-KOL";
                    default -> "EV-MH";
                };
                int next = codesByPrefix.merge(prefix, 1, Integer::sum);
                stations.get(index).setStationCode("%s-%03d".formatted(prefix, next));
            }
        }
        stationRepo.saveAll(stations);

        if (mechanicRepo.count() == 0) {
            mechanicRepo.saveAll(List.of(
                    new Mechanic("Pune EV Assist", "Pune", null,
                            "EV repair, Battery issues, Towing", 18.5204, 73.8567),
                    new Mechanic("Green Wheel Service", "Pune", null,
                            "EV repair, Battery issues", 18.5793, 73.9780),
                    new Mechanic("Kharadi Electric Mobility", "Pune", null,
                            "Battery issues, Towing", 18.5511, 73.9356)
            ));
        }
    }
}
