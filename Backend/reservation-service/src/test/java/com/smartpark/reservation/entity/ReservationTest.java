package com.smartpark.reservation.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartpark.reservation.exception.ConflictException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** Transitions de statut de la doc 5.4.2. */
class ReservationTest {

    private final LocalDateTime now = LocalDateTime.of(2026, 12, 28, 10, 0);

    @Test
    void chaqueTransitionAjouteUneLigneDHistorique() {
        Reservation r = new Reservation();
        r.moveTo(ReservationStatus.PENDING_PAYMENT, "Création", now);
        r.moveTo(ReservationStatus.CONFIRMED, "Paiement réussi", now);

        assertEquals(ReservationStatus.CONFIRMED, r.getStatus());
        assertEquals(2, r.getHistory().size());
        assertEquals(ReservationStatus.PENDING_PAYMENT, r.getHistory().get(1).getFromStatus());
    }

    @Test
    void unStatutFinalNeChangePlus() {
        Reservation r = new Reservation();
        r.moveTo(ReservationStatus.PENDING_PAYMENT, "Création", now);
        r.moveTo(ReservationStatus.EXPIRED, "EXPIRED", now);

        assertThrows(ConflictException.class, () -> r.moveTo(ReservationStatus.CONFIRMED, "Paiement tardif", now));
    }
}
