package com.smartpark.parking.config;

import com.smartpark.parking.entity.*;
import com.smartpark.parking.repository.ParkingRepository;
import com.smartpark.parking.repository.ParkingSpotRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Parkings fictifs, créés seulement si la base est vide (DEMO_DATA=false pour désactiver).
 * "parking-1" est l'identifiant utilisé par les requêtes Postman de MS4.
 */
@Component
@ConditionalOnProperty(name = "parking.demo-data", havingValue = "true")
public class DemoData implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoData.class);
    private static final LocalTime MIDNIGHT = LocalTime.of(23, 59);

    private final ParkingRepository parkings;
    private final ParkingSpotRepository spots;

    public DemoData(ParkingRepository parkings, ParkingSpotRepository spots) {
        this.parkings = parkings;
        this.spots = spots;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (parkings.count() > 0) {
            return;
        }
        create("parking-1", "Parking Démo Centre", "Avenue de la Démo, 1", "Tunis", 36.8000, 10.1800,
                LocalTime.MIN, MIDNIGHT, "3", 10, Map.of("couvert", "oui"));
        create("parking-2", "Parking Démo Lac", "Rue de la Démo, 2", "Tunis", 36.8320, 10.2330,
                LocalTime.of(7, 0), LocalTime.of(22, 0), "2.5", 6, Map.of("hauteurMax", "2.10 m"));
        create("parking-3", "Parking Démo Sousse", "Boulevard de la Démo, 3", "Sousse", 35.8250, 10.6360,
                LocalTime.of(6, 0), MIDNIGHT, "2", 6, Map.of());
        log.info("Données de démonstration créées : parking-1, parking-2, parking-3");
    }

    private void create(String id, String name, String address, String city, double lat, double lng, LocalTime open,
                        LocalTime close, String price, int capacity, Map<String, String> attributes) {
        Parking p = new Parking();
        p.setId(id);
        p.setName(name);
        p.setAddress(address);
        p.setCity(city);
        p.setLatitude(lat);
        p.setLongitude(lng);
        p.setTotalCapacity(capacity + 5); // marge pour ajouter des places pendant une démonstration
        for (DayOfWeek day : DayOfWeek.values()) {
            p.getOpeningHours().add(new OpeningHours(day, open, close, false));
        }
        BigDecimal hour = new BigDecimal(price);
        p.getTariffs().add(new Tariff("STANDARD", hour, hour.multiply(BigDecimal.TEN), "TND"));
        p.getTariffs().add(new Tariff("ELECTRIC", hour.add(BigDecimal.ONE), null, "TND"));
        p.getAttributes().putAll(attributes);
        Parking saved = parkings.save(p);
        for (int i = 1; i <= capacity; i++) {
            SpotType type = i == capacity ? SpotType.PMR : i == capacity - 1 ? SpotType.ELECTRIC : SpotType.STANDARD;
            spots.save(new ParkingSpot(saved, "A-%02d".formatted(i), type));
        }
    }
}
