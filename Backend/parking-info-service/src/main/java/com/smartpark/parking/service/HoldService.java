package com.smartpark.parking.service;

import com.smartpark.parking.dto.HoldRequest;
import com.smartpark.parking.dto.HoldResponse;
import com.smartpark.parking.entity.*;
import com.smartpark.parking.exception.*;
import com.smartpark.parking.repository.ParkingSpotRepository;
import com.smartpark.parking.repository.SpotHoldRepository;
import com.smartpark.parking.security.AccessChecker;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Blocages demandés par MS4 (US07, US09). La ligne du parking est verrouillée (SELECT ... FOR UPDATE) avant toute
 * vérification : deux demandes simultanées ne peuvent pas obtenir la même place.
 * READ_COMMITTED : après l'attente du verrou, les blocages déjà validés par l'autre demande sont visibles.
 */
@Service
public class HoldService {

    private static final Logger log = LoggerFactory.getLogger(HoldService.class);

    public record Result(HoldResponse hold, boolean created) {}

    private final ParkingService parkings;
    private final ParkingSpotRepository spots;
    private final SpotHoldRepository holds;
    private final PeriodRules periods;
    private final AccessChecker access;

    public HoldService(ParkingService parkings, ParkingSpotRepository spots, SpotHoldRepository holds,
                       PeriodRules periods, AccessChecker access) {
        this.parkings = parkings;
        this.spots = spots;
        this.holds = holds;
        this.periods = periods;
        this.access = access;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result hold(String parkingId, HoldRequest req) {
        Parking parking = parkings.lock(parkingId);
        LocalDateTime now = periods.now();

        // Même reservationRef : même blocage (MS4 peut répéter sa demande après une panne réseau)
        Optional<SpotHold> existing = holds.findByReservationRef(req.reservationRef());
        if (existing.isPresent()) {
            SpotHold h = existing.get();
            access.checkOwnerOrAdmin(h.getHeldBy());
            if (h.isExpired(now)) {
                throw new ConflictException("Blocage expiré pour cette réservation");
            }
            if (!h.getSpot().getParking().getId().equals(parkingId) || !h.getStartTime().equals(req.startTime())
                    || !h.getEndTime().equals(req.endTime())) {
                throw new ConflictException("Cette réservation a déjà un blocage différent");
            }
            return new Result(HoldResponse.from(h), false);
        }

        periods.check(req.startTime(), req.endTime());
        if (!parking.isActive()) {
            throw new ConflictException("Parking désactivé");
        }
        if (!parking.isOpenDuring(req.startTime(), req.endTime())) {
            throw new BadRequestException("Période en dehors des horaires d'ouverture du parking");
        }

        ParkingSpot spot = choose(parkingId, req, now);
        Tariff tariff = parking.tariffFor(spot.getType());
        SpotHold h = holds.save(new SpotHold(req.reservationRef(), spot, access.currentSub(), req.startTime(),
                req.endTime(), now.plusMinutes(req.holdDurationMinutes()),
                tariff.amount(Duration.between(req.startTime(), req.endTime())), tariff.getCurrency()));
        log.info("Place {} bloquée jusqu'à {} pour la réservation {}", spot.getSpotNumber(), h.getExpiresAt(),
                h.getReservationRef());
        return new Result(HoldResponse.from(h), true);
    }

    /** Place demandée, sinon choix automatique : STANDARD, puis ELECTRIC. Une place PMR se demande explicitement. */
    private ParkingSpot choose(String parkingId, HoldRequest req, LocalDateTime now) {
        List<ParkingSpot> free = spots.findAvailable(parkingId, req.startTime(), req.endTime(),
                periods.isImmediate(req.startTime()), now);
        if (req.spotId() != null) {
            spots.findByIdAndParkingId(req.spotId(), parkingId)
                    .orElseThrow(() -> new ResourceNotFoundException("Place introuvable dans ce parking"));
            return free.stream().filter(s -> s.getId().equals(req.spotId())).findFirst()
                    .orElseThrow(() -> new ConflictException("Place indisponible sur cette période"));
        }
        return first(free, SpotType.STANDARD).or(() -> first(free, SpotType.ELECTRIC))
                .orElseThrow(() -> new ConflictException("Aucune place disponible"));
    }

    private static Optional<ParkingSpot> first(List<ParkingSpot> free, SpotType type) {
        return free.stream().filter(s -> s.getType() == type).findFirst();
    }

    /** Idempotent. 409 si le blocage a expiré : MS4 rembourse alors le conducteur. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HoldResponse confirm(String holdId) {
        SpotHold h = lock(holdId);
        if (h.isExpired(periods.now())) {
            throw new ConflictException("Blocage expiré");
        }
        if (h.getStatus() == HoldStatus.HELD) {
            h.confirm();
            log.info("Blocage confirmé pour la réservation {}", h.getReservationRef());
        }
        return HoldResponse.from(h);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void release(String holdId) {
        SpotHold h = lock(holdId);
        access.checkOwnerOrAdmin(h.getHeldBy());
        holds.delete(h);
        log.info("Place {} libérée (réservation {})", h.getSpot().getSpotNumber(), h.getReservationRef());
    }

    /** Filet de sécurité (événement ReservationCancelled) : sans effet si MS4 a déjà libéré la place par HTTP. */
    @Transactional
    public void releaseByReservation(String reservationRef) {
        holds.findByReservationRef(reservationRef).ifPresent(h -> {
            holds.delete(h);
            log.info("Place libérée par événement (réservation {})", reservationRef);
        });
    }

    private SpotHold lock(String holdId) {
        parkings.lock(holds.findParkingId(holdId).orElseThrow(HoldService::unknown));
        return holds.findById(holdId).orElseThrow(HoldService::unknown);
    }

    private static ResourceNotFoundException unknown() {
        return new ResourceNotFoundException("Blocage introuvable");
    }
}
