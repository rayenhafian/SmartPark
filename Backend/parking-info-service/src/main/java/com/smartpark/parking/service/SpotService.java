package com.smartpark.parking.service;

import com.smartpark.parking.dto.*;
import com.smartpark.parking.entity.*;
import com.smartpark.parking.exception.*;
import com.smartpark.parking.repository.ParkingSpotRepository;
import com.smartpark.parking.repository.SpotHoldRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Places d'un parking (US13). */
@Service
public class SpotService {

    private final ParkingSpotRepository spots;
    private final SpotHoldRepository holds;
    private final ParkingService parkings;
    private final PeriodRules periods;

    public SpotService(ParkingSpotRepository spots, SpotHoldRepository holds, ParkingService parkings,
                       PeriodRules periods) {
        this.spots = spots;
        this.holds = holds;
        this.parkings = parkings;
        this.periods = periods;
    }

    @Transactional(readOnly = true)
    public List<SpotResponse> list(String parkingId, SpotStatus status) {
        parkings.find(parkingId);
        return (status == null ? spots.findByParkingIdOrderBySpotNumber(parkingId)
                : spots.findByParkingIdAndStatusOrderBySpotNumber(parkingId, status))
                .stream().map(SpotResponse::from).toList();
    }

    /** Le parking est verrouillé : deux ajouts simultanés ne peuvent pas dépasser la capacité. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SpotResponse create(String parkingId, CreateSpotRequest req) {
        Parking parking = parkings.lock(parkingId);
        String number = req.spotNumber().trim();
        if (spots.existsByParkingIdAndSpotNumberIgnoreCase(parkingId, number)) {
            throw new ConflictException("La place " + number + " existe déjà dans ce parking");
        }
        if (spots.countByParkingId(parkingId) >= parking.getTotalCapacity()) {
            throw new ConflictException("Capacité du parking atteinte (" + parking.getTotalCapacity() + ")");
        }
        SpotType type = req.type() == null ? SpotType.STANDARD : req.type();
        return SpotResponse.from(spots.save(new ParkingSpot(parking, number, type)));
    }

    @Transactional
    public SpotResponse update(String spotId, UpdateSpotRequest req) {
        ParkingSpot spot = lock(spotId);
        spot.setType(req.type());
        if (req.outOfService()) {
            spot.setStatus(SpotStatus.OUT_OF_SERVICE);
        } else if (spot.getStatus() == SpotStatus.OUT_OF_SERVICE) {
            spot.setStatus(SpotStatus.FREE); // l'état réel arrivera avec la prochaine mesure du capteur
        }
        return SpotResponse.from(spot);
    }

    /** Verrou du parking d'abord : aucun blocage ne peut être posé pendant la suppression. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(String spotId) {
        parkings.lock(spots.findParkingId(spotId)
                .orElseThrow(() -> new ResourceNotFoundException("Place introuvable")));
        if (holds.countActive(spotId, periods.now()) > 0) {
            throw new ConflictException("Place bloquée ou réservée : suppression impossible");
        }
        ParkingSpot spot = lock(spotId);
        holds.deleteBySpotId(spotId);
        spots.delete(spot);
    }

    private ParkingSpot lock(String spotId) {
        return spots.lockById(spotId).orElseThrow(() -> new ResourceNotFoundException("Place introuvable"));
    }
}
