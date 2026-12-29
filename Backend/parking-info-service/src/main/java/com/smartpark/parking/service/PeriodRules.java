package com.smartpark.parking.service;

import com.smartpark.parking.exception.BadRequestException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Règles communes à la disponibilité et au blocage : heure de référence et période [start, end) valide. */
@Component
public class PeriodRules {

    private final Clock clock;
    private final Duration immediateWindow;

    public PeriodRules(Clock clock, @Value("${parking.immediate-window:5m}") Duration immediateWindow) {
        this.clock = clock;
        this.immediateWindow = immediateWindow;
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    public void check(LocalDateTime start, LocalDateTime end) {
        if (!end.isAfter(start)) {
            throw new BadRequestException("La fin doit être postérieure au début");
        }
        if (start.isBefore(now().minusMinutes(1))) {
            throw new BadRequestException("La période demandée est dans le passé");
        }
    }

    /** La période commence maintenant : une place occupée physiquement n'est pas disponible. */
    public boolean isImmediate(LocalDateTime start) {
        return !start.isAfter(now().plus(immediateWindow));
    }
}
