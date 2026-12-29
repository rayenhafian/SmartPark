package com.smartpark.reservation.dto;

import com.smartpark.reservation.entity.Reservation;
import com.smartpark.reservation.entity.ReservationStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ReservationResponse(
        Long id, String reservationRef, String driverKeycloakId, String parkingId, String spotId, String spotNumber,
        String vehiclePlate, LocalDateTime startTime, LocalDateTime endTime, BigDecimal amount, String currency,
        ReservationStatus status, LocalDateTime expiresAt, String paymentReference,
        LocalDateTime cancelledAt, String cancellationReason, LocalDateTime createdAt, LocalDateTime updatedAt) {

    public static ReservationResponse from(Reservation r) {
        return new ReservationResponse(r.getId(), r.getReservationRef(), r.getDriverKeycloakId(), r.getParkingId(),
                r.getSpotId(), r.getSpotNumber(), r.getVehiclePlate(), r.getStartTime(), r.getEndTime(),
                r.getAmount(), r.getCurrency(), r.getStatus(), r.getExpiresAt(), r.getPaymentReference(),
                r.getCancelledAt(), r.getCancellationReason(), r.getCreatedAt(), r.getUpdatedAt());
    }
}
