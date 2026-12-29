package com.smartpark.reservation.dto;

import com.smartpark.reservation.entity.Reservation;
import com.smartpark.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Réponse 201 (doc 5.4.3) + checkoutUrl : page de paiement à ouvrir par le conducteur. */
public record CreateReservationResponse(Long reservationId, String reservationRef, ReservationStatus status,
                                        String spotNumber, BigDecimal amount, String currency,
                                        LocalDateTime expiresAt, String paymentReference, String checkoutUrl) {

    public static CreateReservationResponse from(Reservation r, String checkoutUrl) {
        return new CreateReservationResponse(r.getId(), r.getReservationRef(), r.getStatus(), r.getSpotNumber(),
                r.getAmount(), r.getCurrency(), r.getExpiresAt(), r.getPaymentReference(), checkoutUrl);
    }
}
