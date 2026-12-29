package com.smartpark.parking.repository;

import com.smartpark.parking.entity.ParkingSpot;
import com.smartpark.parking.entity.SpotStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ParkingSpotRepository extends JpaRepository<ParkingSpot, String> {

    List<ParkingSpot> findByParkingIdOrderBySpotNumber(String parkingId);

    List<ParkingSpot> findByParkingIdAndStatusOrderBySpotNumber(String parkingId, SpotStatus status);

    Optional<ParkingSpot> findByIdAndParkingId(String id, String parkingId);

    boolean existsByParkingIdAndSpotNumberIgnoreCase(String parkingId, String spotNumber);

    long countByParkingId(String parkingId);

    long countByStatus(SpotStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ParkingSpot s where s.id = :id")
    Optional<ParkingSpot> lockById(String id);

    @Query("select s.parking.id from ParkingSpot s where s.id = :id")
    Optional<String> findParkingId(String id);

    @Query("select max(s.lastSensorUpdate) from ParkingSpot s where s.parking.id = :parkingId")
    LocalDateTime lastSensorUpdate(String parkingId);

    /**
     * Places sans blocage actif sur [start, end). Un blocage HELD expiré ne compte plus, même s'il n'est pas encore
     * supprimé. immediate = période qui commence maintenant : une place OCCUPIED est alors indisponible.
     */
    @Query("""
            select s from ParkingSpot s
            where s.parking.id = :parkingId and s.status <> com.smartpark.parking.entity.SpotStatus.OUT_OF_SERVICE
              and (:immediate = false or s.status <> com.smartpark.parking.entity.SpotStatus.OCCUPIED)
              and not exists (select h.id from SpotHold h where h.spot = s
                    and h.startTime < :end and h.endTime > :start
                    and (h.status = com.smartpark.parking.entity.HoldStatus.CONFIRMED or h.expiresAt > :now))
            order by s.spotNumber""")
    List<ParkingSpot> findAvailable(String parkingId, LocalDateTime start, LocalDateTime end, boolean immediate,
                                    LocalDateTime now);
}
