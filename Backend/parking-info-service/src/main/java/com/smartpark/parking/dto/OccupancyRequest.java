package com.smartpark.parking.dto;

import com.smartpark.parking.entity.SensorSource;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;

/** source absente : IOT. */
public record OccupancyRequest(
        @NotBlank @Size(max = 64) String eventId,
        @NotBlank @Size(max = 36) String parkingId,
        @NotBlank @Size(max = 36) String spotId,
        @NotNull Boolean occupied,
        @NotNull LocalDateTime timestamp,
        SensorSource source) {
}
