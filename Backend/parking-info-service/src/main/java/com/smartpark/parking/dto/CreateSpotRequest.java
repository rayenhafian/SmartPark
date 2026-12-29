package com.smartpark.parking.dto;

import com.smartpark.parking.entity.SpotType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** type absent : STANDARD. */
public record CreateSpotRequest(@NotBlank @Size(max = 30) String spotNumber, SpotType type) {
}
