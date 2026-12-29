package com.smartpark.parking.dto;

import com.smartpark.parking.entity.SpotType;
import java.time.LocalDateTime;
import java.util.Map;

/** open : parking actif et ouvert pendant toute la période. updatedAt : dernière mesure des capteurs. */
public record AvailabilityResponse(String parkingId, LocalDateTime start, LocalDateTime end, boolean open,
                                   int totalCapacity, long availableSpots, Map<SpotType, Long> availableByType,
                                   LocalDateTime updatedAt) {
}
