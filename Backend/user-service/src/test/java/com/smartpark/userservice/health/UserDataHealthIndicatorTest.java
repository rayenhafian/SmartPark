package com.smartpark.userservice.health;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.smartpark.userservice.repository.UserProfileRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;

class UserDataHealthIndicatorTest {

    private final UserProfileRepository repository = mock(UserProfileRepository.class);
    private final UserDataHealthIndicator indicator = new UserDataHealthIndicator(repository);

    @Test
    void upWhenDatabaseIsReadable() {
        when(repository.count()).thenReturn(5L);
        when(repository.countByActiveTrue()).thenReturn(4L);

        Health h = indicator.health();

        assertEquals(Status.UP, h.getStatus());
        assertEquals(5L, h.getDetails().get("profiles"));
        assertEquals(4L, h.getDetails().get("activeProfiles"));
    }

    @Test
    void downWhenDatabaseFails() {
        when(repository.count()).thenThrow(new RuntimeException("MySQL injoignable"));

        Health h = indicator.health();

        assertEquals(Status.DOWN, h.getStatus());
        assertEquals("indisponible", h.getDetails().get("driverValidation"));
    }
}
