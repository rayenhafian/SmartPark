package com.smartpark.parking.service;

import com.smartpark.parking.dto.OccupancyRequest;
import com.smartpark.parking.dto.OccupancyResponse;
import com.smartpark.parking.dto.OccupancyResponse.Result;
import com.smartpark.parking.entity.*;
import com.smartpark.parking.exception.BadRequestException;
import com.smartpark.parking.exception.ResourceNotFoundException;
import com.smartpark.parking.messaging.OutboxPublisher;
import com.smartpark.parking.messaging.ParkingOccupancyUpdated;
import com.smartpark.parking.repository.ParkingSpotRepository;
import com.smartpark.parking.repository.SensorEventRepository;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Mesures des capteurs IoT ou du simulateur (US16). Traitement idempotent. */
@Service
public class SensorService {

    private final ParkingSpotRepository spots;
    private final SensorEventRepository events;
    private final OutboxPublisher outbox;
    private final PeriodRules periods;

    public SensorService(ParkingSpotRepository spots, SensorEventRepository events, OutboxPublisher outbox,
                         PeriodRules periods) {
        this.spots = spots;
        this.events = events;
        this.outbox = outbox;
        this.periods = periods;
    }

    /** La place est verrouillée : ses mesures sont traitées une par une, doublons compris. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OccupancyResponse process(OccupancyRequest req) {
        LocalDateTime now = periods.now();
        // Un capteur mal réglé, en avance, ferait ignorer toutes les mesures suivantes
        if (req.timestamp().isAfter(now.plusMinutes(5))) {
            throw new BadRequestException("timestamp : dans le futur");
        }
        ParkingSpot spot = spots.lockById(req.spotId())
                .filter(s -> s.getParking().getId().equals(req.parkingId()))
                .orElseThrow(() -> new ResourceNotFoundException("Place introuvable dans ce parking"));
        if (events.existsByEventId(req.eventId())) {
            return answer(req, Result.DUPLICATE, now);
        }
        SensorSource source = req.source() == null ? SensorSource.IOT : req.source();
        events.save(new SensorEvent(req.eventId(), req.parkingId(), req.spotId(), req.occupied(), req.timestamp(),
                source, now));
        if (spot.getStatus() == SpotStatus.OUT_OF_SERVICE
                || spot.getLastSensorUpdate() != null && !req.timestamp().isAfter(spot.getLastSensorUpdate())) {
            return answer(req, Result.IGNORED, now);
        }

        SpotStatus status = req.occupied() ? SpotStatus.OCCUPIED : SpotStatus.FREE;
        boolean changed = spot.getStatus() != status;
        spot.setStatus(status);
        spot.setLastSensorUpdate(req.timestamp());
        OccupancyResponse answer = answer(req, Result.APPLIED, now);
        if (changed) {
            outbox.record(ParkingOccupancyUpdated.of(req, source, answer.availableSpots(),
                    spot.getParking().getTotalCapacity()));
        }
        return answer;
    }

    private OccupancyResponse answer(OccupancyRequest req, Result result, LocalDateTime now) {
        long available = spots.findAvailable(req.parkingId(), now, now.plusMinutes(1), true, now).size();
        return new OccupancyResponse(req.eventId(), result, available);
    }
}
