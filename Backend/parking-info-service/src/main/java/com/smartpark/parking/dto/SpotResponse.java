package com.smartpark.parking.dto;

import com.smartpark.parking.entity.*;
import java.time.LocalDateTime;

public record SpotResponse(String id, String parkingId, String spotNumber, SpotType type, SpotStatus status,
                           LocalDateTime lastSensorUpdate) {

    public static SpotResponse from(ParkingSpot s) {
        return new SpotResponse(s.getId(), s.getParking().getId(), s.getSpotNumber(), s.getType(), s.getStatus(),
                s.getLastSensorUpdate());
    }
}
