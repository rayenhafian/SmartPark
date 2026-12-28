package com.smartpark.reservation.messaging;

import com.smartpark.reservation.entity.Reservation;
import com.smartpark.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Événement publié par MS4 : ReservationCreated, ReservationConfirmed ou ReservationCancelled. */
public record ReservationEvent(String eventId, String eventType, String reservationRef, String driverKeycloakId,
                               String parkingId, String spotId, LocalDateTime startTime, LocalDateTime endTime,
                               BigDecimal amount, String currency, ReservationStatus status, String reason,
                               LocalDateTime occurredAt) {

    public static ReservationEvent of(String type, Reservation r, String reason, LocalDateTime at) {
        // eventId déterministe : une republication garde le même identifiant
        return new ReservationEvent("evt-" + r.getReservationRef() + "-" + type, type, r.getReservationRef(),
                r.getDriverKeycloakId(), r.getParkingId(), r.getSpotId(), r.getStartTime(), r.getEndTime(),
                r.getAmount(), r.getCurrency(), r.getStatus(), reason, at);
    }
}
