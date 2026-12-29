package com.smartpark.parking.scheduler;

import com.smartpark.parking.repository.SensorEventRepository;
import com.smartpark.parking.repository.SpotHoldRepository;
import com.smartpark.parking.service.PeriodRules;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Blocages expirés (toutes les minutes), puis historique de plus de 30 jours. */
@Component
public class CleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(CleanupScheduler.class);

    private final SpotHoldRepository holds;
    private final SensorEventRepository events;
    private final PeriodRules periods;

    public CleanupScheduler(SpotHoldRepository holds, SensorEventRepository events, PeriodRules periods) {
        this.holds = holds;
        this.events = events;
        this.periods = periods;
    }

    @Scheduled(fixedDelayString = "${parking.cleanup-delay-ms:60000}",
            initialDelayString = "${parking.cleanup-delay-ms:60000}")
    @Transactional
    public void cleanUp() {
        LocalDateTime now = periods.now();
        int expired = holds.deleteExpired(now);
        if (expired > 0) {
            log.info("{} blocage(s) expiré(s) supprimé(s)", expired);
        }
        LocalDateTime limit = now.minusDays(30);
        holds.deleteEndedBefore(limit);
        events.deleteReceivedBefore(limit);
    }
}
