package com.smartpark.reservation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

/** spotId null : MS3 choisit une place libre. Le conducteur vient du JWT, jamais du corps. */
public record CreateReservationRequest(
        @NotBlank @Size(max = 64) String parkingId,
        @Size(max = 64) String spotId,
        @NotNull LocalDateTime startTime,
        @NotNull LocalDateTime endTime,
        @Size(max = 20) String vehiclePlate) {
}
