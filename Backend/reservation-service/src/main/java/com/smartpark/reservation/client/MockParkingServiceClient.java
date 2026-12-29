package com.smartpark.reservation.client;

import com.smartpark.reservation.exception.ConflictException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * MS3 SIMULÉ en mémoire, uniquement avec le profil "mock-ms3" : tester MS4 tant que parking-info-service
 * n'est pas dans develop. Un parking fictif de 5 places à 3 TND l'heure, sans horaires.
 */
@Component
@Primary
@Profile("mock-ms3")
public class MockParkingServiceClient implements ParkingServiceClient {

    private static final Logger log = LoggerFactory.getLogger(MockParkingServiceClient.class);

    private record Hold(String key, LocalDateTime start, LocalDateTime end) {}

    private final Map<String, Hold> holds = new ConcurrentHashMap<>();

    @Override
    public synchronized HoldResponse hold(String parkingId, HoldRequest req) {
        for (int i = 1; i <= 5; i++) {
            String spotId = "spot-" + i;
            String key = parkingId + "/" + spotId;
            boolean wanted = req.spotId() == null || req.spotId().equals(spotId);
            boolean free = holds.values().stream().noneMatch(h -> h.key().equals(key)
                    && h.start().isBefore(req.endTime()) && h.end().isAfter(req.startTime()));
            if (wanted && free) {
                String holdId = UUID.randomUUID().toString();
                holds.put(holdId, new Hold(key, req.startTime(), req.endTime()));
                long hours = (Duration.between(req.startTime(), req.endTime()).toMinutes() + 59) / 60;
                log.info("[MS3 SIMULÉ] place {} bloquée ({})", key, holdId);
                return new HoldResponse(holdId, spotId, "A-" + i, null, BigDecimal.valueOf(3 * hours), "TND");
            }
        }
        throw new ConflictException("Aucune place disponible");
    }

    @Override
    public void confirm(String holdId) {
        if (!holds.containsKey(holdId)) {
            throw new ConflictException("Blocage expiré avant confirmation");
        }
        log.info("[MS3 SIMULÉ] blocage {} confirmé", holdId);
    }

    @Override
    public void release(String holdId) {
        holds.remove(holdId);
        log.info("[MS3 SIMULÉ] blocage {} libéré", holdId);
    }
}
