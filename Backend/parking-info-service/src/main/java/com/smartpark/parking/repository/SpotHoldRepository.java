package com.smartpark.parking.repository;

import com.smartpark.parking.entity.HoldStatus;
import com.smartpark.parking.entity.SpotHold;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SpotHoldRepository extends JpaRepository<SpotHold, String> {

    Optional<SpotHold> findByReservationRef(String reservationRef);

    @Query("select h.spot.parking.id from SpotHold h where h.id = :id")
    Optional<String> findParkingId(String id);

    @Query("""
            select count(h) from SpotHold h where h.spot.id = :spotId and h.endTime > :now
              and (h.status = com.smartpark.parking.entity.HoldStatus.CONFIRMED or h.expiresAt > :now)""")
    long countActive(String spotId, LocalDateTime now);

    long countByStatusAndEndTimeAfter(HoldStatus status, LocalDateTime now);

    long countByStatusAndExpiresAtAfter(HoldStatus status, LocalDateTime now);

    void deleteBySpotId(String spotId);

    @Modifying
    @Query("delete from SpotHold h where h.status = com.smartpark.parking.entity.HoldStatus.HELD and h.expiresAt <= :now")
    int deleteExpired(LocalDateTime now);

    @Modifying
    @Query("delete from SpotHold h where h.endTime < :limit")
    int deleteEndedBefore(LocalDateTime limit);
}
