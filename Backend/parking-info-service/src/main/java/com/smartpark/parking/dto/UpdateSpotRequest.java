package com.smartpark.parking.dto;

import com.smartpark.parking.entity.SpotType;
import jakarta.validation.constraints.NotNull;

/** L'occupation n'est pas modifiable ici : elle vient des capteurs. */
public record UpdateSpotRequest(@NotNull SpotType type, @NotNull Boolean outOfService) {
}
