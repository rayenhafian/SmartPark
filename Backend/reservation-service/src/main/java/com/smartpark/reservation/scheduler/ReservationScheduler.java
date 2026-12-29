package com.smartpark.reservation.scheduler;

import com.smartpark.reservation.repository.ReservationRepository;
import com.smartpark.reservation.service.ReservationLifecycle;
import java.util.List;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Toutes les minutes : confirmations à reprendre, expirations, fins de période, libérations et remboursements. */
@Component
public class ReservationScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReservationScheduler.class);

    private final ReservationRepository reservations;
    private final ReservationLifecycle lifecycle;

    public ReservationScheduler(ReservationRepository reservations, ReservationLifecycle lifecycle) {
        this.reservations = reservations;
        this.lifecycle = lifecycle;
    }

    @Scheduled(fixedDelayString = "${reservation.scheduler-delay-ms:60000}",
            initialDelayString = "${reservation.scheduler-initial-delay-ms:15000}")
    public void run() {
        each(reservations.findPaidToConfirm(lifecycle.now()), lifecycle::confirmPaid);
        each(reservations.findToExpire(lifecycle.now()), lifecycle::expire);
        each(reservations.findToComplete(lifecycle.now()), lifecycle::complete);
        each(reservations.findWithPendingActions(), lifecycle::runPendingActions);
    }

    /** Une réservation en erreur ne bloque pas les autres. */
    private static void each(List<Long> ids, Consumer<Long> action) {
        for (Long id : ids) {
            try {
                action.accept(id);
            } catch (RuntimeException e) {
                log.warn("Réservation {} : reprise au prochain passage ({})", id, e.getMessage());
            }
        }
    }
}
