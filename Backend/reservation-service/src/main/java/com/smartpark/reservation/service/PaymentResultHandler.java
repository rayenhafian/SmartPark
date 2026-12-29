package com.smartpark.reservation.service;

import com.smartpark.reservation.entity.Reservation;
import com.smartpark.reservation.entity.ReservationStatus;
import com.smartpark.reservation.exception.ConflictException;
import com.smartpark.reservation.exception.DependencyUnavailableException;
import com.smartpark.reservation.exception.ResourceNotFoundException;
import com.smartpark.reservation.messaging.PaymentResultEvent;
import com.smartpark.reservation.repository.ReservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Résultats de paiement (doc 5.4.4). Idempotent : un événement reçu deux fois n'a qu'un seul effet. */
@Service
public class PaymentResultHandler {

    private static final Logger log = LoggerFactory.getLogger(PaymentResultHandler.class);

    private final ReservationRepository reservations;
    private final ReservationLifecycle lifecycle;

    public PaymentResultHandler(ReservationRepository reservations, ReservationLifecycle lifecycle) {
        this.reservations = reservations;
        this.lifecycle = lifecycle;
    }

    public void succeeded(PaymentResultEvent event) {
        Long id = find(event);
        lifecycle.update(id, r -> {
            checkPayment(r, event);
            if (r.getPaidAt() == null) {
                r.setPaidAt(lifecycle.now());
                r.setPaymentReference(event.paymentRef());
                if (r.getStatus() != ReservationStatus.PENDING_PAYMENT) {
                    log.warn("ANOMALIE : paiement {} reçu pour la réservation {} ({}) : remboursement demandé",
                            event.paymentRef(), r.getReservationRef(), r.getStatus());
                    r.setRefundPending(true);
                }
            }
            return null;
        });
        try {
            lifecycle.confirmPaid(id);
        } catch (DependencyUnavailableException e) {
            // Paiement enregistré, confirmation non déclarée : reprise planifiée jusqu'à expiresAt
            log.warn("Réservation {} payée, confirmation à reprendre : {}", event.reservationRef(), e.getMessage());
        }
        lifecycle.runPendingActions(id);
    }

    public void failed(PaymentResultEvent event) {
        Long id = find(event);
        lifecycle.update(id, r -> {
            checkPayment(r, event);
            if (r.getStatus() == ReservationStatus.PENDING_PAYMENT && r.getPaidAt() == null) {
                String reason = event.failureReason() == null ? "" : " : " + event.failureReason();
                lifecycle.close(r, ReservationStatus.PAYMENT_FAILED, "Paiement refusé" + reason);
            }
            return null;
        });
        lifecycle.runPendingActions(id);
    }

    private Long find(PaymentResultEvent event) {
        return reservations.findByReservationRef(event.reservationRef()).map(Reservation::getId)
                .orElseThrow(() -> new ResourceNotFoundException("Réservation inconnue : " + event.reservationRef()));
    }

    /** La référence peut être encore absente si l'événement arrive avant la réponse HTTP de MS5. */
    private static void checkPayment(Reservation r, PaymentResultEvent event) {
        if (event.paymentRef() == null
                || r.getPaymentReference() != null && !r.getPaymentReference().equals(event.paymentRef())) {
            throw new ConflictException("Référence de paiement inattendue : " + event.paymentRef());
        }
    }
}
