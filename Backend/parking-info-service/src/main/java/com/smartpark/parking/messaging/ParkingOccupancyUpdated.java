package com.smartpark.parking.messaging;

import com.smartpark.parking.dto.OccupancyRequest;
import com.smartpark.parking.entity.SensorSource;
import java.time.LocalDateTime;

/** Événement publié par MS3 à chaque changement d'occupation (doc 5.3.4). */
public record ParkingOccupancyUpdated(String eventId, String eventType, String parkingId, String spotId,
                                      boolean occupied, long availableSpots, int totalCapacity,
                                      LocalDateTime occurredAt, SensorSource source) {

    public static ParkingOccupancyUpdated of(OccupancyRequest req, SensorSource source, long available, int capacity) {
        return new ParkingOccupancyUpdated(req.eventId(), "ParkingOccupancyUpdated", req.parkingId(), req.spotId(),
                req.occupied(), available, capacity, req.timestamp(), source);
    }
}
