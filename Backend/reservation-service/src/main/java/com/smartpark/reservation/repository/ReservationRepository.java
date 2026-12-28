package com.smartpark.reservation.repository;

import com.smartpark.reservation.entity.Reservation;
import com.smartpark.reservation.entity.ReservationStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    Optional<Reservation> findByReservationRef(String reservationRef);

    Page<Reservation> findByDriverKeycloakId(String driverKeycloakId, Pageable pageable);

    Page<Reservation> findByDriverKeycloakIdAndStatus(String driverKeycloakId, ReservationStatus status, Pageable pageable);

    Page<Reservation> findByStatus(ReservationStatus status, Pageable pageable);

    long countByStatus(ReservationStatus status);

    long countByReleasePendingTrueOrRefundPendingTrue();

    // ---- Tâche planifiée : uniquement les identifiants, chaque réservation a sa propre transaction
    @Query("select r.id from Reservation r where r.status = com.smartpark.reservation.entity.ReservationStatus.PENDING_PAYMENT"
            + " and r.paidAt is not null and r.expiresAt > :now")
    List<Long> findPaidToConfirm(LocalDateTime now);

    @Query("select r.id from Reservation r where r.status = com.smartpark.reservation.entity.ReservationStatus.PENDING_PAYMENT"
            + " and r.expiresAt <= :now")
    List<Long> findToExpire(LocalDateTime now);

    @Query("select r.id from Reservation r where r.status = com.smartpark.reservation.entity.ReservationStatus.CONFIRMED"
            + " and r.endTime <= :now")
    List<Long> findToComplete(LocalDateTime now);

    @Query("select r.id from Reservation r where r.releasePending = true or r.refundPending = true")
    List<Long> findWithPendingActions();
}
