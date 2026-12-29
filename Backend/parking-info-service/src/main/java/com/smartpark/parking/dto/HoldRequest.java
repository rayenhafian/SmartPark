package com.smartpark.parking.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;

/** Même contrat que ParkingServiceClient.HoldRequest de MS4. spotId null : MS3 choisit la place. */
public record HoldRequest(
        @NotBlank @Size(max = 36) String reservationRef,
        @Size(max = 36) String spotId,
        @NotNull LocalDateTime startTime,
        @NotNull LocalDateTime endTime,
        @NotNull @Min(1) @Max(60) Long holdDurationMinutes) {
}
