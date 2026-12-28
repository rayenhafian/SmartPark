package com.smartpark.reservation.service;

import com.smartpark.reservation.client.ParkingServiceClient;
import com.smartpark.reservation.client.PaymentServiceClient;
import com.smartpark.reservation.client.PaymentServiceClient.RefundRequest;
import com.smartpark.reservation.entity.Reservation;
import com.smartpark.reservation.entity.ReservationStatus;
import com.smartpark.reservation.exception.ConflictException;
import com.smartpark.reservation.exception.ResourceNotFoundException;
import com.smartpark.reservation.messaging.OutboxPublisher;
import com.smartpark.reservation.repository.ReservationRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.function.Consumer;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Changements de statut et compensations. Les appels distants sont faits HORS transaction :
 * le statut et les actions restantes (releasePending, refundPending) sont d'abord enregistrés, puis exécutés.
 * Si MS3 ou MS5 est en panne, ou si MS4 s'arrête, la tâche planifiée reprend ces actions.
 */
@Component
public class ReservationLifecycle {

    private static final Logger log = LoggerFactory.getLogger(ReservationLifecycle.class);
    private static final int MAX_ATTEMPTS = 3;

    private final ReservationRepository reservations;
    private final ParkingServiceClient parking;
    private final PaymentServiceClient payment;
    private final QrCodeService qrCodes;
    private final OutboxPublisher events;
    private final TransactionTemplate tx;
    private final Clock clock;

    public ReservationLifecycle(ReservationRepository reservations, ParkingServiceClient parking,
                                PaymentServiceClient payment, QrCodeService qrCodes, OutboxPublisher events,
                                PlatformTransactionManager tm, Clock clock) {
        this.reservations = reservations;
        this.parking = parking;
        this.payment = payment;
        this.qrCodes = qrCodes;
        this.events = events;
        this.tx = new TransactionTemplate(tm);
        this.clock = clock;
    }

    /** Transaction courte ; en cas de conflit de version, relit la réservation et recommence. */
    public <T> T update(Long id, Function<Reservation, T> change) {
        for (int attempt = 1; ; attempt++) {
            try {
                return tx.execute(s -> change.apply(reservations.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Réservation introuvable"))));
            } catch (OptimisticLockingFailureException e) {
                if (attempt == MAX_ATTEMPTS) {
                    throw e;
                }
            }
        }
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    /** Clôture sans suite : statut final, place à libérer, remboursement si un paiement a été reçu. */
    public void close(Reservation r, ReservationStatus status, String reason) {
        r.moveTo(status, reason, now());
        r.setReleasePending(true);
        r.setRefundPending(r.getPaidAt() != null);
        if (status != ReservationStatus.PAYMENT_FAILED) { // l'échec est déjà annoncé par PaymentFailed (MS5)
            r.setCancelledAt(now());
            r.setCancellationReason(reason);
            events.record("ReservationCancelled", r, reason);
        }
    }

    /**
     * Réservation payée : confirme le blocage dans MS3, puis passe en CONFIRMED avec le QR code.
     * Lève une exception si MS3 est en panne : la réservation reste PENDING_PAYMENT.
     */
    public void confirmPaid(Long id) {
        String holdId = update(id, r -> r.getStatus() == ReservationStatus.PENDING_PAYMENT && r.getPaidAt() != null
                ? r.getHoldId() : null);
        if (holdId == null) {
            return;
        }
        boolean held = true;
        try {
            parking.confirm(holdId);
        } catch (ConflictException e) {
            held = false;
        }
        boolean confirmed = held;
        update(id, r -> {
            if (r.getStatus() == ReservationStatus.PENDING_PAYMENT) {
                if (confirmed) {
                    r.moveTo(ReservationStatus.CONFIRMED, "Paiement réussi", now());
                    r.setQrCode(qrCodes.generate(r, now()));
                    events.record("ReservationConfirmed", r, null);
                    log.info("Réservation {} confirmée", r.getReservationRef());
                } else {
                    log.warn("Réservation {} payée mais blocage expiré : remboursement", r.getReservationRef());
                    close(r, ReservationStatus.EXPIRED, "Blocage expiré avant confirmation");
                }
            } else if (confirmed && r.getStatus() != ReservationStatus.CONFIRMED) {
                r.setReleasePending(true); // annulée pendant l'appel : le blocage confirmé doit être rendu
            }
            return null;
        });
        runPendingActions(id);
    }

    /** Passe en EXPIRED une réservation non confirmée à temps. */
    public void expire(Long id) {
        update(id, r -> {
            if (r.getStatus() == ReservationStatus.PENDING_PAYMENT && !r.getExpiresAt().isAfter(now())) {
                close(r, ReservationStatus.EXPIRED, "EXPIRED");
                log.info("Réservation {} expirée", r.getReservationRef());
            }
            return null;
        });
        runPendingActions(id);
    }

    public void complete(Long id) {
        update(id, r -> {
            if (r.getStatus() == ReservationStatus.CONFIRMED) {
                r.moveTo(ReservationStatus.COMPLETED, "Période terminée", now());
            }
            return null;
        });
    }

    /** Libération MS3 et remboursement MS5 en attente. Ne lève jamais d'exception : ce qui échoue sera repris. */
    public void runPendingActions(Long id) {
        record Todo(boolean release, boolean refund, String holdId, String paymentRef, RefundRequest request) {}
        Todo todo = update(id, r -> new Todo(r.isReleasePending(), r.isRefundPending(), r.getHoldId(),
                r.getPaymentReference(), new RefundRequest(r.getAmount(), r.getCancellationReason())));
        if (todo.release()) {
            attempt(id, "libération de la place", () -> parking.release(todo.holdId()), r -> r.setReleasePending(false));
        }
        if (todo.refund()) {
            attempt(id, "remboursement", () -> payment.refund(todo.paymentRef(), todo.request()),
                    r -> r.setRefundPending(false));
        }
    }

    private void attempt(Long id, String label, Runnable call, Consumer<Reservation> done) {
        try {
            call.run();
            update(id, r -> {
                done.accept(r);
                return null;
            });
            log.info("Réservation {} : {} effectué(e)", id, label);
        } catch (RuntimeException e) {
            log.warn("Réservation {} : {} à reprendre ({})", id, label, e.getMessage());
        }
    }
}
