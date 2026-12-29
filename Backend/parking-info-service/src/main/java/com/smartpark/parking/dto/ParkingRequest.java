package com.smartpark.parking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;

public record ParkingRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 200) String address,
        @NotBlank @Size(max = 80) String city,
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
        @NotNull @PositiveOrZero Integer totalCapacity,
        @NotEmpty List<@Valid @NotNull OpeningHoursDto> openingHours,
        @NotEmpty List<@Valid @NotNull TariffDto> tariffs,
        Map<@NotBlank @Size(max = 50) String, @Size(max = 200) String> attributes) {
}
