package com.smartpark.parking.health;

import com.smartpark.parking.entity.HoldStatus;
import com.smartpark.parking.entity.SpotStatus;
import com.smartpark.parking.repository.*;
import com.smartpark.parking.service.PeriodRules;
import java.time.LocalDateTime;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/** Composant "parkingData" de /actuator/health : MS3 peut lire parking_db, sinon DOWN dans Eureka. */
@Component("parkingData")
public class ParkingDataHealthIndicator implements HealthIndicator {

    private final ParkingRepository parkings;
    private final ParkingSpotRepository spots;
    private final SpotHoldRepository holds;
    private final PeriodRules periods;

    public ParkingDataHealthIndicator(ParkingRepository parkings, ParkingSpotRepository spots,
                                      SpotHoldRepository holds, PeriodRules periods) {
        this.parkings = parkings;
        this.spots = spots;
        this.holds = holds;
        this.periods = periods;
    }

    @Override
    public Health health() {
        try {
            LocalDateTime now = periods.now();
            return Health.up()
                    .withDetail("activeParkings", parkings.countByActiveTrue())
                    .withDetail("spots", spots.count())
                    .withDetail("occupiedSpots", spots.countByStatus(SpotStatus.OCCUPIED))
                    .withDetail("heldSpots", holds.countByStatusAndExpiresAtAfter(HoldStatus.HELD, now))
                    .withDetail("confirmedHolds", holds.countByStatusAndEndTimeAfter(HoldStatus.CONFIRMED, now))
                    .build();
        } catch (Exception e) {
            return Health.down().withDetail("error", e.getClass().getSimpleName()).build();
        }
    }
}
