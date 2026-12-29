package com.smartpark.reservation.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartpark.reservation.entity.ReservationStatus;
import com.smartpark.reservation.repository.ReservationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;

class ReservationDataHealthIndicatorTest {

    private final ReservationRepository repository = mock(ReservationRepository.class);
    private final ReservationDataHealthIndicator indicator = new ReservationDataHealthIndicator(repository);

    @Test
    void upWhenDatabaseIsReadable() {
        when(repository.countByStatus(ReservationStatus.CONFIRMED)).thenReturn(4L);

        Health h = indicator.health();

        assertEquals(Status.UP, h.getStatus());
        assertEquals(4L, h.getDetails().get("confirmed"));
    }

    @Test
    void downWhenDatabaseFails() {
        when(repository.countByStatus(any())).thenThrow(new RuntimeException("MySQL injoignable"));

        assertEquals(Status.DOWN, indicator.health().getStatus());
    }
}
