package com.smartpark.reservation.health;

import com.smartpark.reservation.entity.ReservationStatus;
import com.smartpark.reservation.repository.ReservationRepository;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/** Composant "reservationData" de /actuator/health : MS4 peut lire reservation_db, sinon DOWN dans Eureka. */
@Component("reservationData")
public class ReservationDataHealthIndicator implements HealthIndicator {

    private final ReservationRepository repository;

    public ReservationDataHealthIndicator(ReservationRepository repository) {
        this.repository = repository;
    }

    @Override
    public Health health() {
        try {
            return Health.up()
                    .withDetail("pendingPayment", repository.countByStatus(ReservationStatus.PENDING_PAYMENT))
                    .withDetail("confirmed", repository.countByStatus(ReservationStatus.CONFIRMED))
                    .withDetail("actionsToRetry", repository.countByReleasePendingTrueOrRefundPendingTrue())
                    .build();
        } catch (Exception e) {
            return Health.down().withDetail("error", e.getClass().getSimpleName()).build();
        }
    }
}
